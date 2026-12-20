output "app_url" {
  description = "HTTPS URL served by the ALB."
  value       = "https://${var.domain_name}"
}

output "load_balancer_dns_name" {
  description = "Create a DNS alias for domain_name to this ALB if no Route 53 zone was supplied."
  value       = aws_lb.app.dns_name
}

output "ecr_backend_repository_url" { value = aws_ecr_repository.backend.repository_url }
output "ecr_frontend_repository_url" { value = aws_ecr_repository.frontend.repository_url }
output "ecs_cluster_name" { value = aws_ecs_cluster.app.name }
output "ecs_backend_service_name" { value = aws_ecs_service.backend.name }
output "ecs_frontend_service_name" { value = aws_ecs_service.frontend.name }
output "github_deploy_role_arn" {
  description = "Set this as the GitHub Actions variable AWS_ROLE_ARN."
  value       = aws_iam_role.github_deploy.arn
}
output "alarm_topic_arn" {
  description = "Subscribe your email or incident channel to receive CloudWatch alarms."
  value       = aws_sns_topic.alarms.arn
}
output "resume_bucket_name" { value = aws_s3_bucket.resumes.bucket }
