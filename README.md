# JobTrack

[![JobTrack developer portfolio](docs/images/portfolio-banner.png)](docs/media/JobTrack_Portfolio_Demo.mp4)

### Built by Vinod · Java Full Stack Developer

[LinkedIn](https://www.linkedin.com/in/vinodmare/) · [Email](mailto:vinodmare05@gmail.com) · [▶ Watch the 90-second demo](docs/media/JobTrack_Portfolio_Demo.mp4)

[![CI](https://github.com/vinodmare/JobTrack/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/vinodmare/JobTrack/actions/workflows/ci.yml)
`Java 21` · `Spring Boot` · `React` · `TypeScript` · `MySQL` · `Redis` · `Docker`

JobTrack is a full-stack job application workspace for tracking opportunities, organizing follow-ups and reviewing progress. It brings the application pipeline, job discovery, resume analysis and career insights into one interface.

## Portfolio demo

**[Watch the 90-second video](docs/media/JobTrack_Portfolio_Demo.mp4)** · [Download MP4](docs/media/JobTrack_Portfolio_Demo.mp4?raw=1)

The 1080p walkthrough uses real local screenshots, application source excerpts, MySQL table names and Docker runtime information. It includes an original instrumental soundtrack and on-screen captions.

## Features

- **Application tracking** — manage stages, follow-ups, status history, filters and CSV export.
- **Dashboard and analytics** — review pipeline counts, activity trends, conversion and upcoming steps.
- **Job discovery and matching** — search and filter opportunities, save jobs and compare them with resume skills when a job provider is configured.
- **Resume workspace** — upload resumes, review analysis reports and compare saved results. Local analysis is available without an OpenAI API key.
- **Interview and career planning** — organize interview preparation and review career-guidance reports.
- **Notifications** — view in-app updates and use optional email delivery.

## Application architecture

![JobTrack architecture showing the React frontend, Spring Boot backend, MySQL, Redis, local file storage and optional integrations](docs/architecture.svg)

The React interface calls the Spring Boot REST API. Application services use Spring Data JPA with MySQL, Redis for shared caching and counters, and a local volume for resume files in the Compose setup. Job search, remote analysis and email integrations are optional.

The repository includes a Terraform and GitHub Actions foundation for an AWS deployment using ECS, RDS and ECR. Local Compose execution was verified for the demo. A live AWS deployment has not been verified.

## Screenshots

<table>
  <tr>
    <td width="50%"><a href="docs/images/dashboard.png"><img src="docs/images/dashboard.png" alt="JobTrack dashboard with application metrics and charts" width="100%"></a><br><strong>Dashboard</strong> · Pipeline activity and insights</td>
    <td width="50%"><a href="docs/images/applications.png"><img src="docs/images/applications.png" alt="JobTrack application list and filters" width="100%"></a><br><strong>Applications</strong> · Search, filter and review</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/images/discover.png"><img src="docs/images/discover.png" alt="JobTrack job discovery search form" width="100%"></a><br><strong>Discover jobs</strong> · Search with role and location filters</td>
    <td width="50%"><a href="docs/images/analytics.png"><img src="docs/images/analytics.png" alt="JobTrack analytics dashboard" width="100%"></a><br><strong>Analytics</strong> · Application and pipeline reporting</td>
  </tr>
</table>

Screenshots use the local development demo account. [View sign-in screen](docs/images/login.png).

## Run locally

Install Docker Desktop with Docker Compose, then run these commands from PowerShell.

```powershell
git clone https://github.com/vinodmare/JobTrack.git
Set-Location JobTrack
Copy-Item .env.example .env
docker compose up --build -d
docker compose ps
```

Open [http://localhost:3000](http://localhost:3000). To stop the services, run `docker compose down`.

For development commands, configuration options and API details, see the [Project Guide](docs/PROJECT_GUIDE.md). The [Terraform guide](infra/terraform/README.md) covers the deployment foundation.

## Repository structure

```text
JobTrack/
├── frontend/             React and TypeScript interface
├── backend/              Spring Boot application and database migrations
├── infra/terraform/      AWS infrastructure foundation
├── docs/
│   ├── architecture.svg  Architecture diagram
│   ├── images/           Portfolio banner and application screenshots
│   ├── media/            Portfolio demonstration video
│   └── PROJECT_GUIDE.md  Detailed setup and phase documentation
├── scripts/              Project helper scripts
├── .github/workflows/    CI and deployment workflows
├── .env.example          Local configuration template
└── docker-compose.yml    Local service orchestration
```

## Vinod

**Java Full Stack Developer**

[LinkedIn](https://www.linkedin.com/in/vinodmare/) · [vinodmare05@gmail.com](mailto:vinodmare05@gmail.com)
