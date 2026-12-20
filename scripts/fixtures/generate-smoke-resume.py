"""Generate a small text-based PDF used only by scripts/smoke-test.sh."""
from pathlib import Path

content_lines = [
    "Sample Candidate",
    "Software Engineer",
    "Skills:",
    "Java, Spring Boot, SQL, Docker",
    "Experience:",
    "4 years of experience building backend services",
    "Education:",
    "Bachelor of Computer Science",
    "Email: sample@example.invalid",
    "Phone: +1 555 123 4567",
    "Address: 10 Example Road",
]
commands = ["BT", "/F1 12 Tf", "50 750 Td"]
for line in content_lines:
    escaped = line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
    commands.append(f"({escaped}) Tj")
    commands.append("0 -18 Td")
commands.append("ET")
stream = ("\n".join(commands) + "\n").encode("ascii")
objects = [
    b"<< /Type /Catalog /Pages 2 0 R >>",
    b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
    b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
    b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
    b"<< /Length " + str(len(stream)).encode("ascii") + b" >>\nstream\n" + stream + b"endstream",
]
pdf = bytearray(b"%PDF-1.4\n%\xe2\xe3\xcf\xd3\n")
offsets = [0]
for index, body in enumerate(objects, start=1):
    offsets.append(len(pdf))
    pdf.extend(f"{index} 0 obj\n".encode("ascii"))
    pdf.extend(body)
    pdf.extend(b"\nendobj\n")
xref = len(pdf)
pdf.extend(f"xref\n0 {len(objects) + 1}\n".encode("ascii"))
pdf.extend(b"0000000000 65535 f \n")
for offset in offsets[1:]:
    pdf.extend(f"{offset:010d} 00000 n \n".encode("ascii"))
pdf.extend(f"trailer\n<< /Size {len(objects) + 1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode("ascii"))
destination = Path(__file__).with_name("resume-smoke.pdf")
destination.write_bytes(pdf)
print(f"Wrote {destination} ({len(pdf)} bytes)")
