#!/usr/bin/env bash
# End-to-end API walkthrough with curl: auth rotation/revocation, application history/tags,
# filtering, archive/restore, CSV export and refused cross-user access. Exits on first failure.
# Usage: scripts/smoke-test.sh [base-url]      (default http://localhost:8080)   Requires: curl, jq
set -euo pipefail
BASE="${1:-http://localhost:8080}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RUN="$(date +%s)-$RANDOM"
PASS="Password123!"

step() { printf '\n\033[1m== %s\033[0m\n' "$*"; }
# expect <label> <expected-http-code> <curl args...>   -> body in $BODY
expect() {
  local label="$1" want="$2"; shift 2
  local out code
  out="$(curl -sS -w $'\n%{http_code}' "$@")"
  code="${out##*$'\n'}"; BODY="${out%$'\n'*}"
  if [[ "$code" != "$want" ]]; then
    echo "FAIL: $label -> HTTP $code (wanted $want)"; echo "$BODY"; exit 1
  fi
  echo "ok   $label -> HTTP $code"
}

step "Health"
expect "GET /actuator/health" 200 "$BASE/actuator/health"

step "Register two users"
expect "register Alice" 201 -X POST "$BASE/api/auth/register" -H 'Content-Type: application/json' \
  -d "{\"name\":\"Alice\",\"email\":\"alice-$RUN@example.com\",\"password\":\"$PASS\"}"
A_REFRESH=$(jq -r .refreshToken <<<"$BODY")
expect "register Bob" 201 -X POST "$BASE/api/auth/register" -H 'Content-Type: application/json' \
  -d "{\"name\":\"Bob\",\"email\":\"bob-$RUN@example.com\",\"password\":\"$PASS\"}"
B_TOKEN=$(jq -r .accessToken <<<"$BODY")

step "Login + me + rotate refresh token (Alice)"
expect "login Alice" 200 -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
  -d "{\"email\":\"alice-$RUN@example.com\",\"password\":\"$PASS\"}"
A_TOKEN=$(jq -r .accessToken <<<"$BODY")
A_LOGIN_REFRESH=$(jq -r .refreshToken <<<"$BODY")
expect "wrong password is refused" 401 -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
  -d "{\"email\":\"alice-$RUN@example.com\",\"password\":\"nope-nope-nope\"}"
expect "GET /me without token is refused" 401 "$BASE/api/auth/me"
expect "GET /me" 200 "$BASE/api/auth/me" -H "Authorization: Bearer $A_TOKEN"
step "Discover jobs + private saved searches"
expect "job source status" 200 "$BASE/api/jobs/sources" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq length <<<"$BODY")" -ge 2 ]] || { echo "FAIL: expected configured source metadata"; exit 1; }
expect "browse discovered jobs with filters" 200 "$BASE/api/jobs?q=java&remote=true&page=0&size=10" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq -r '.page == 0 and .size == 10' <<<"$BODY")" == "true" ]] || { echo "FAIL: invalid discovery page"; exit 1; }
expect "save a private search" 201 -X POST "$BASE/api/saved-searches" -H "Authorization: Bearer $A_TOKEN" \
  -H 'Content-Type: application/json' -d '{"name":"Remote Java","keywords":"Java","remote":true,"frequency":"NEVER"}'
SEARCH_ID=$(jq -r .id <<<"$BODY")
expect "list Alice saved searches" 200 "$BASE/api/saved-searches" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq length <<<"$BODY")" == 1 ]] || { echo "FAIL: Alice saved-search list"; exit 1; }
expect "Bob cannot see Alice saved searches" 200 "$BASE/api/saved-searches" -H "Authorization: Bearer $B_TOKEN"
[[ "$(jq length <<<"$BODY")" == 0 ]] || { echo "FAIL: saved search leaked to Bob"; exit 1; }
expect "Bob cannot update Alice saved search" 404 -X PUT "$BASE/api/saved-searches/$SEARCH_ID" \
  -H "Authorization: Bearer $B_TOKEN" -H 'Content-Type: application/json' \
  -d '{"name":"Hacked","frequency":"NEVER"}'
expect "Alice deletes saved search" 204 -X DELETE "$BASE/api/saved-searches/$SEARCH_ID" -H "Authorization: Bearer $A_TOKEN"
expect "refresh rotates the registered session" 200 -X POST "$BASE/api/auth/refresh" -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$A_REFRESH\"}"
A_ROTATED_REFRESH=$(jq -r .refreshToken <<<"$BODY")
expect "replayed old refresh token is refused" 401 -X POST "$BASE/api/auth/refresh" -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$A_REFRESH\"}"
expect "replay revokes the new token in that family" 401 -X POST "$BASE/api/auth/refresh" -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$A_ROTATED_REFRESH\"}"

step "Create applications (Alice)"
create() { # company role status
  expect "create $1" 201 -X POST "$BASE/api/applications" -H "Authorization: Bearer $A_TOKEN" \
    -H 'Content-Type: application/json' -d "{\"company\":\"$1\",\"roleTitle\":\"$2\",\"status\":\"$3\",\"source\":\"MANUAL\",\"tags\":[\"Java\",\"Smoke\"]}"
}
create "Acme" "Backend Engineer" APPLIED; APP_ID=$(jq -r .id <<<"$BODY")
create "Globex" "Platform Engineer" OFFER
create "Initech" "Java Developer" APPLIED

step "List with filters"
expect "list all" 200 "$BASE/api/applications" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq .totalElements <<<"$BODY")" == 3 ]] || { echo "FAIL: expected 3"; exit 1; }
expect "filter status=APPLIED" 200 "$BASE/api/applications?status=APPLIED" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq .totalElements <<<"$BODY")" == 2 ]] || { echo "FAIL: expected 2 APPLIED"; exit 1; }
expect "search q=platform" 200 "$BASE/api/applications?q=platform" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq -r '.content[0].company' <<<"$BODY")" == "Globex" ]] || { echo "FAIL: search"; exit 1; }
expect "sort company,asc + page size 2" 200 "$BASE/api/applications?sort=company,asc&size=2" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq -r '.content[0].company' <<<"$BODY")" == "Acme" && "$(jq .totalPages <<<"$BODY")" == 2 ]] || { echo "FAIL: sort/page"; exit 1; }
expect "stats" 200 "$BASE/api/applications/stats" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq .byStatus.APPLIED <<<"$BODY")" == 2 ]] || { echo "FAIL: stats"; exit 1; }

step "Update + quick status change (Alice)"
expect "PUT" 200 -X PUT "$BASE/api/applications/$APP_ID" -H "Authorization: Bearer $A_TOKEN" -H 'Content-Type: application/json' \
  -d '{"company":"Acme Corp","roleTitle":"Senior Backend Engineer","status":"SCREENING","salaryMin":90000,"salaryMax":120000}'
expect "PATCH status" 200 -X PATCH "$BASE/api/applications/$APP_ID/status" -H "Authorization: Bearer $A_TOKEN" \
  -H 'Content-Type: application/json' -d '{"status":"INTERVIEW"}'
expect "status history" 200 "$BASE/api/applications/$APP_ID/history" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq length <<<"$BODY")" == 3 ]] || { echo "FAIL: expected initial status plus two transitions"; exit 1; }
expect "formula-safe CSV export" 200 "$BASE/api/applications/export.csv" -H "Authorization: Bearer $A_TOKEN"
[[ "$BODY" == *"company,roleTitle,status"* && "$BODY" == *"Acme Corp"* ]] || { echo "FAIL: CSV export contents"; exit 1; }
expect "follow-up date validation" 400 -X POST "$BASE/api/applications" -H "Authorization: Bearer $A_TOKEN" \
  -H 'Content-Type: application/json' -d '{"company":"Bad Dates","roleTitle":"Engineer","status":"APPLIED","appliedDate":"2030-02-02","nextFollowUpDate":"2030-02-01"}'
expect "add interview" 201 -X POST "$BASE/api/applications/$APP_ID/interviews" -H "Authorization: Bearer $A_TOKEN" \
  -H 'Content-Type: application/json' -d '{"type":"TECHNICAL","scheduledAt":"2030-01-15T10:00:00Z","notes":"System design"}'
INTERVIEW_ID=$(jq -r .id <<<"$BODY")
expect "validation error shape" 400 -X POST "$BASE/api/applications" -H "Authorization: Bearer $A_TOKEN" \
  -H 'Content-Type: application/json' -d '{"company":""}'
jq -e '.timestamp and .status == 400 and (.fieldErrors | length > 0)' <<<"$BODY" >/dev/null || { echo "FAIL: error shape"; exit 1; }

step "Cross-user access must be refused (Bob -> Alice's data)"
expect "Bob GET Alice's application" 404 "$BASE/api/applications/$APP_ID" -H "Authorization: Bearer $B_TOKEN"
expect "Bob PUT Alice's application" 404 -X PUT "$BASE/api/applications/$APP_ID" -H "Authorization: Bearer $B_TOKEN" \
  -H 'Content-Type: application/json' -d '{"company":"Hacked","roleTitle":"x","status":"REJECTED"}'
expect "Bob PATCH Alice's status" 404 -X PATCH "$BASE/api/applications/$APP_ID/status" -H "Authorization: Bearer $B_TOKEN" \
  -H 'Content-Type: application/json' -d '{"status":"WITHDRAWN"}'
expect "Bob DELETE Alice's application" 404 -X DELETE "$BASE/api/applications/$APP_ID" -H "Authorization: Bearer $B_TOKEN"
expect "Bob list Alice's interviews" 404 "$BASE/api/applications/$APP_ID/interviews" -H "Authorization: Bearer $B_TOKEN"
expect "Bob DELETE Alice's interview" 404 -X DELETE "$BASE/api/applications/$APP_ID/interviews/$INTERVIEW_ID" -H "Authorization: Bearer $B_TOKEN"
expect "Bob's own list is empty" 200 "$BASE/api/applications" -H "Authorization: Bearer $B_TOKEN"
[[ "$(jq .totalElements <<<"$BODY")" == 0 ]] || { echo "FAIL: Bob sees data"; exit 1; }
expect "Bob cannot see Alice's history" 404 "$BASE/api/applications/$APP_ID/history" -H "Authorization: Bearer $B_TOKEN"
expect "Bob CSV excludes Alice's data" 200 "$BASE/api/applications/export.csv" -H "Authorization: Bearer $B_TOKEN"
[[ "$BODY" != *"Acme Corp"* ]] || { echo "FAIL: CSV leaked another user's application"; exit 1; }
expect "Alice's data untouched" 200 "$BASE/api/applications/$APP_ID" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq -r .company <<<"$BODY")" == "Acme Corp" ]] || { echo "FAIL: data changed"; exit 1; }

step "Archive + restore (Alice)"
expect "archive application" 204 -X DELETE "$BASE/api/applications/$APP_ID" -H "Authorization: Bearer $A_TOKEN"
expect "active GET after archive" 404 "$BASE/api/applications/$APP_ID" -H "Authorization: Bearer $A_TOKEN"
expect "archived list" 200 "$BASE/api/applications/archived" -H "Authorization: Bearer $A_TOKEN"
[[ "$(jq -r '.content[0].company' <<<"$BODY")" == "Acme Corp" ]] || { echo "FAIL: archived application missing"; exit 1; }
expect "restore application" 200 -X POST "$BASE/api/applications/$APP_ID/restore" -H "Authorization: Bearer $A_TOKEN"
expect "GET after restore" 200 "$BASE/api/applications/$APP_ID" -H "Authorization: Bearer $A_TOKEN"

step "Logout and logout all"
expect "logout current session" 204 -X POST "$BASE/api/auth/logout" -H "Authorization: Bearer $A_TOKEN" \
  -H 'Content-Type: application/json' -d "{\"refreshToken\":\"$A_LOGIN_REFRESH\"}"
expect "logged-out refresh is refused" 401 -X POST "$BASE/api/auth/refresh" -H 'Content-Type: application/json' \
  -d "{\"refreshToken\":\"$A_LOGIN_REFRESH\"}"
expect "login for logout-all" 200 -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
  -d "{\"email\":\"alice-$RUN@example.com\",\"password\":\"$PASS\"}"
A_ALL_TOKEN=$(jq -r .accessToken <<<"$BODY")
A_ALL_REFRESH=$(jq -r .refreshToken <<<"$BODY")
expect "logout all sessions" 204 -X POST "$BASE/api/auth/logout-all" -H "Authorization: Bearer $A_ALL_TOKEN"
expect "logout-all refresh is refused" 401 -X POST "$BASE/api/auth/refresh" -H 'Content-Type: application/json' \
  -d "{\"refreshToken\":\"$A_ALL_REFRESH\"}"

step "Resume upload, privacy, and account deletion"
expect "upload resume PDF" 201 -X POST "$BASE/api/resumes" -H "Authorization: Bearer $A_ALL_TOKEN" \
  -F "file=@$SCRIPT_DIR/fixtures/resume-smoke.pdf;type=application/pdf"
RESUME_ID=$(jq -r .id <<<"$BODY")
[[ "$(jq -r '.primary' <<<"$BODY")" == "true" && "$(jq -r '.parsed.estimatedYearsExperience' <<<"$BODY")" == 4 ]] || { echo "FAIL: resume parsing/primary selection"; exit 1; }
[[ "$(jq -r '.parsed.contactStrippedPreview' <<<"$BODY")" != *"sample@example.invalid"* ]] || { echo "FAIL: contact detail remained in parsed preview"; exit 1; }
[[ "$(jq -r '.parsed.contactStrippedPreview' <<<"$BODY")" != *"555 123 4567"* ]] || { echo "FAIL: phone number remained in parsed preview"; exit 1; }
expect "list own resumes" 200 "$BASE/api/resumes" -H "Authorization: Bearer $A_ALL_TOKEN"
[[ "$(jq length <<<"$BODY")" == 1 ]] || { echo "FAIL: expected one resume"; exit 1; }
expect "upload a second resume" 201 -X POST "$BASE/api/resumes" -H "Authorization: Bearer $A_ALL_TOKEN" \
  -F "file=@$SCRIPT_DIR/fixtures/resume-smoke.pdf;type=application/pdf"
SECOND_RESUME_ID=$(jq -r .id <<<"$BODY")
[[ "$(jq -r '.primary' <<<"$BODY")" == "false" ]] || { echo "FAIL: second resume should not be primary by default"; exit 1; }
expect "make second resume primary" 200 -X POST "$BASE/api/resumes/$SECOND_RESUME_ID/primary" -H "Authorization: Bearer $A_ALL_TOKEN"
[[ "$(jq -r '.primary' <<<"$BODY")" == "true" ]] || { echo "FAIL: second resume did not become primary"; exit 1; }
expect "list two resumes and one primary" 200 "$BASE/api/resumes" -H "Authorization: Bearer $A_ALL_TOKEN"
[[ "$(jq length <<<"$BODY")" == 2 && "$(jq '[.[] | select(.primary)] | length' <<<"$BODY")" == 1 ]] || { echo "FAIL: resume list/primary invariant"; exit 1; }
expect "Bob's resume list is empty" 200 "$BASE/api/resumes" -H "Authorization: Bearer $B_TOKEN"
[[ "$(jq length <<<"$BODY")" == 0 ]] || { echo "FAIL: Bob sees Alice's resumes"; exit 1; }
expect "Bob cannot read Alice's resume" 404 "$BASE/api/resumes/$RESUME_ID" -H "Authorization: Bearer $B_TOKEN"
expect "Bob cannot change Alice's primary resume" 404 -X POST "$BASE/api/resumes/$RESUME_ID/primary" -H "Authorization: Bearer $B_TOKEN"
expect "Bob cannot delete Alice's resume" 404 -X DELETE "$BASE/api/resumes/$RESUME_ID" -H "Authorization: Bearer $B_TOKEN"
step "Resume analysis, caching, history, and privacy"
ANALYSIS_REQUEST='{"targetRole":"Backend Engineer","jobDescription":"Build Java services with Docker and automated tests."}'
expect "analyze resume with fake provider" 201 -X POST "$BASE/api/resumes/$RESUME_ID/analysis" -H "Authorization: Bearer $A_ALL_TOKEN" \
  -H 'Content-Type: application/json' -d "$ANALYSIS_REQUEST"
[[ "$(jq -r '.overallScore >= 0 and .overallScore <= 100' <<<"$BODY")" == "true" && "$(jq -r .model <<<"$BODY")" == "jobtrack-fake-v1" ]] || { echo "FAIL: invalid analysis report"; exit 1; }
[[ "$(jq -r .targetRole <<<"$BODY")" == "Backend Engineer" ]] || { echo "FAIL: target role not applied"; exit 1; }
expect "cached repeat analysis" 201 -X POST "$BASE/api/resumes/$RESUME_ID/analysis" -H "Authorization: Bearer $A_ALL_TOKEN" \
  -H 'Content-Type: application/json' -d "$ANALYSIS_REQUEST"
[[ "$(jq -r .cached <<<"$BODY")" == "true" ]] || { echo "FAIL: repeated analysis was not cached"; exit 1; }
expect "analysis history" 200 "$BASE/api/resumes/$RESUME_ID/analysis" -H "Authorization: Bearer $A_ALL_TOKEN"
[[ "$(jq length <<<"$BODY")" == 2 && "$(jq '[.[] | select(.cached)] | length' <<<"$BODY")" == 1 ]] || { echo "FAIL: analysis history/cache was not saved"; exit 1; }
expect "Bob cannot read Alice's analysis history" 404 "$BASE/api/resumes/$RESUME_ID/analysis" -H "Authorization: Bearer $B_TOKEN"
expect "Bob cannot analyze Alice's resume" 404 -X POST "$BASE/api/resumes/$RESUME_ID/analysis" -H "Authorization: Bearer $B_TOKEN" \
  -H 'Content-Type: application/json' -d "$ANALYSIS_REQUEST"
expect "Alice deletes her first resume" 204 -X DELETE "$BASE/api/resumes/$RESUME_ID" -H "Authorization: Bearer $A_ALL_TOKEN"
expect "deleted resume is no longer visible" 404 "$BASE/api/resumes/$RESUME_ID" -H "Authorization: Bearer $A_ALL_TOKEN"
expect "deleted resume analysis history is no longer visible" 404 "$BASE/api/resumes/$RESUME_ID/analysis" -H "Authorization: Bearer $A_ALL_TOKEN"
expect "delete account requires the current password" 204 -X DELETE "$BASE/api/auth/account" \
  -H "Authorization: Bearer $A_ALL_TOKEN" -H 'Content-Type: application/json' -d "{\"password\":\"$PASS\"}"
expect "deleted account refresh session is refused" 401 -X POST "$BASE/api/auth/refresh" -H 'Content-Type: application/json' \
  -d "{\"refreshToken\":\"$A_ALL_REFRESH\"}"

printf '\n\033[1;32mAll smoke-test checks passed.\033[0m\n'
