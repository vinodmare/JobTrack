# AWS deployment setup

This Terraform configuration provisions a small, private-network ECS Fargate deployment. It does not run automatically from pull requests and no AWS resources are created by the application workflow until an administrator bootstraps this stack.

## Prerequisites

- An AWS account, AWS CLI, Terraform 1.10+, Docker, and permission to create the resources in `main.tf`.
- A real GitHub repository whose default deployment branch is `main`.
- A DNS hostname you control and an ACM certificate for that name in the selected region. Request and validate the certificate before Terraform apply. For Route 53 DNS, Terraform can optionally add the final ALB alias record.
- A globally unique S3 bucket name for Terraform state. Terraform state includes the generated JWT and Redis secrets, so retain access controls and bucket versioning.

## 1. Create the encrypted remote state bucket

Run once with an administrator AWS profile, using a bucket name that includes a unique suffix:

```powershell
cd infra/terraform
./bootstrap-state.ps1 -BucketName jobtrack-tfstate-123456789012-ap-south-1 -Region ap-south-1
```

The script enables versioning, blocks public access, enables server-side encryption, and denies non-TLS access. State locking uses S3's native lock file. Do not commit state, plans, or `terraform.tfvars`.

## 2. Configure and review Terraform

```powershell
Copy-Item terraform.tfvars.example terraform.tfvars
# Edit terraform.tfvars: use the real OWNER/REPOSITORY, domain, and issued ACM certificate ARN.
terraform init `
  -backend-config="bucket=jobtrack-tfstate-123456789012-ap-south-1" `
  -backend-config="key=jobtrack/prod.tfstate" `
  -backend-config="region=ap-south-1" `
  -backend-config="encrypt=true" `
  -backend-config="use_lockfile=true"
terraform fmt -recursive
terraform validate
terraform plan -var="service_desired_count=0" -out=jobtrack.tfplan
terraform apply jobtrack.tfplan
```

Review the plan before applying: it creates billable resources (one NAT gateway, ALB, RDS MySQL, ElastiCache Redis, ECS task definitions/services, S3, ECR, CloudWatch, Secrets Manager and IAM). The initial ECS desired count is zero so no task starts before the first container images are published. `terraform apply` stores generated credentials in the encrypted remote state and in Secrets Manager. Protect both.

If the AWS account already has the GitHub OIDC provider, import it instead of trying to create a duplicate:

```powershell
terraform import aws_iam_openid_connect_provider.github arn:aws:iam::123456789012:oidc-provider/token.actions.githubusercontent.com
```

If no Route 53 zone ID was supplied, create an `A` alias for the hostname to the `load_balancer_dns_name` output. The ACM certificate must already be issued and cover that hostname.

## 3. Connect GitHub Actions to AWS

Create repository **variables** (not credentials) under **Settings → Secrets and variables → Actions → Variables**:

| Variable | Value |
|---|---|
| `AWS_REGION` | Same region used for Terraform, normally `ap-south-1` |
| `AWS_ROLE_ARN` | Terraform output `github_deploy_role_arn` |
| `APP_DOMAIN` | Hostname only, such as `jobs.your-domain.com` |

Create a GitHub Environment named `production` and restrict it to the `main` branch. The OIDC trust policy only accepts this repository's `main` branch, and the role can push to these two ECR repositories and update only the JobTrack ECS services/task roles. It does not use stored AWS access keys.

Push to `main` to build and deploy. The backend starts Flyway migrations before its health endpoint turns healthy. The deploy action waits for ECS stability and then scales each service to one task. Migrations must remain additive so the previous image can safely run during deployment and rollback.

## 4. Roll back

ECS deployment circuit breakers automatically restore the last healthy task definition when a replacement fails its health checks. To roll back a healthy but unwanted release, open **Actions → Deploy to AWS ECS → Run workflow** and enter the previous commit SHA in `image_tag`. The workflow reuses that ECR image, deploys the old backend and waits for health before restoring the frontend. Keep a known-good tag among the 20 images retained by the ECR lifecycle policy.

Flyway migrations are forward-only. Roll application code back over additive migrations; never edit a migration that has run. For a destructive data/schema incident, stop writes and restore the RDS snapshot to a new database before switching the task definition. S3 versioning allows recovery of deleted or overwritten resume objects; account deletion still intentionally removes a user's objects.

CloudWatch logs are retained for 30 days. CPU, memory, ALB 5xx, and RDS CPU alarms publish to the `alarm_topic_arn` output. Subscribe an email or incident endpoint to this SNS topic after apply.

## Cost notes

For a low-volume, always-on demo in `ap-south-1`, budget roughly **US$120–220/month** before tax, data egress, backups beyond included retention, and optional email/AI providers. This is an order-of-magnitude estimate for two single ECS tasks, a Single-AZ `db.t4g.small` with 20 GB storage, one `cache.t4g.micro`, one ALB, and one NAT gateway; traffic, cross-AZ transfer, log volume, and regional prices can move it materially. The NAT gateway and ALB bill while idle; turning task counts to zero does not stop those charges, RDS storage, or the cache node. Verify the exact workload in the [AWS Pricing Calculator](https://calculator.aws/) before applying. Pricing depends on allocated CPU/memory for Fargate, instance/storage hours for RDS and ElastiCache, processed traffic for ALB, and hourly plus processed-GB charges for NAT ([Fargate](https://aws.amazon.com/fargate/pricing/), [RDS for MySQL](https://aws.amazon.com/rds/mysql/pricing/), [ElastiCache](https://aws.amazon.com/elasticache/pricing/), [ALB](https://aws.amazon.com/elasticloadbalancing/pricing/), [NAT gateway](https://docs.aws.amazon.com/vpc/latest/userguide/nat-gateway-pricing.html)).

To stop most variable spend after a demo, first scale both ECS services to zero and then delete the stack after confirming backups and user resumes are preserved. RDS deletion protection and the resume bucket's `force_destroy=false` intentionally require deliberate review before destroying persistent data.
