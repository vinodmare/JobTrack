variable "aws_region" {
  description = "AWS region for the application stack."
  type        = string
  default     = "ap-south-1"
}

variable "project_name" {
  description = "Short stable prefix used in AWS resource names."
  type        = string
  default     = "jobtrack"
}

variable "environment" {
  description = "Deployment environment name."
  type        = string
  default     = "prod"
}

variable "github_repository" {
  description = "GitHub OWNER/REPOSITORY allowed to deploy from its main branch."
  type        = string

  validation {
    condition     = can(regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$", var.github_repository)) && !contains(["OWNER/REPOSITORY", "owner/repository"], var.github_repository)
    error_message = "Set github_repository to the real GitHub OWNER/REPOSITORY before applying."
  }
}

variable "domain_name" {
  description = "Public app hostname, for example jobs.example.com. Point its DNS to the ALB."
  type        = string

  validation {
    condition     = can(regex("^[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$", var.domain_name)) && !strcontains(lower(var.domain_name), "example.")
    error_message = "Set domain_name to a real DNS hostname you control."
  }
}

variable "acm_certificate_arn" {
  description = "Issued ACM certificate ARN in aws_region, covering domain_name."
  type        = string

  validation {
    condition     = startswith(var.acm_certificate_arn, "arn:")
    error_message = "An issued ACM certificate in the selected region is required for HTTPS."
  }
}

variable "route53_zone_id" {
  description = "Optional Route 53 hosted zone ID. If omitted, create the DNS alias manually."
  type        = string
  default     = null
  nullable    = true
}

variable "service_desired_count" {
  description = "Initial number of tasks per ECS service. Keep at 0 while bootstrapping before the first image is pushed."
  type        = number
  default     = 0

  validation {
    condition     = var.service_desired_count >= 0 && var.service_desired_count <= 10
    error_message = "service_desired_count must be between 0 and 10."
  }
}

variable "image_tag" {
  description = "Image tag used by the task definitions; the initial ECS services start at count zero."
  type        = string
  default     = "bootstrap"
}

variable "vpc_cidr" {
  description = "CIDR range reserved for the app VPC."
  type        = string
  default     = "10.42.0.0/16"
}

variable "database_name" {
  description = "MySQL database name."
  type        = string
  default     = "jobtrack"
}

variable "database_username" {
  description = "RDS application database master name; its generated password is managed by RDS/Secrets Manager."
  type        = string
  default     = "jobtrack_app"
}

variable "database_instance_class" {
  description = "Small Single-AZ RDS size for a portfolio demo; increase for production traffic."
  type        = string
  default     = "db.t4g.small"
}

variable "database_allocated_storage_gb" {
  description = "Initial encrypted gp3 RDS storage."
  type        = number
  default     = 20
}

variable "redis_node_type" {
  description = "Small ElastiCache Redis node for low-volume deployment."
  type        = string
  default     = "cache.t4g.micro"
}

variable "redis_engine_version" {
  description = "ElastiCache Redis OSS version available in aws_region."
  type        = string
  default     = "7.1"
}

variable "resume_bucket_force_destroy" {
  description = "Keep false so Terraform refuses to destroy a bucket containing user resumes."
  type        = bool
  default     = false
}
