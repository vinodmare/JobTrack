param(
  [Parameter(Mandatory = $true)]
  [ValidatePattern('^[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]$')]
  [string] $BucketName,
  [string] $Region = 'ap-south-1'
)

$ErrorActionPreference = 'Stop'

aws sts get-caller-identity | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'AWS CLI credentials are not configured.' }

aws s3api head-bucket --bucket $BucketName 2>$null | Out-Null
$exists = ($LASTEXITCODE -eq 0)
if (-not $exists) {
  if ($Region -eq 'us-east-1') {
    aws s3api create-bucket --bucket $BucketName --region $Region | Out-Null
  } else {
    aws s3api create-bucket --bucket $BucketName --region $Region --create-bucket-configuration LocationConstraint=$Region | Out-Null
  }
  if ($LASTEXITCODE -ne 0) { throw 'Could not create the Terraform state bucket. Confirm its name is globally unique.' }
}

aws s3api put-public-access-block --bucket $BucketName --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true | Out-Null
aws s3api put-bucket-versioning --bucket $BucketName --versioning-configuration Status=Enabled | Out-Null
aws s3api put-bucket-encryption --bucket $BucketName --server-side-encryption-configuration '{"Rules":[{"ApplyServerSideEncryptionByDefault":{"SSEAlgorithm":"AES256"}}]}' | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not configure encryption on the state bucket.' }

$policy = '{"Version":"2012-10-17","Statement":[{"Sid":"DenyInsecureTransport","Effect":"Deny","Principal":"*","Action":"s3:*","Resource":["arn:aws:s3:::' + $BucketName + '","arn:aws:s3:::' + $BucketName + '/*"],"Condition":{"Bool":{"aws:SecureTransport":"false"}}}]}'
aws s3api put-bucket-policy --bucket $BucketName --policy $policy | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not require TLS for the Terraform state bucket.' }

Write-Output "Encrypted, versioned Terraform state bucket is ready: $BucketName ($Region)."
