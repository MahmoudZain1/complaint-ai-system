# AI-Powered E-Commerce Complaint Management System

A durable, graph-based AI agent system for automating the e-commerce complaint lifecycle. Built with **Spring Boot 4.2**, **Spring AI 2.1**, and **Spring AI Agent (`GraphAgent` + `CheckpointFeature`)**, featuring RAG-based response generation with `pgvector`, prompt-injection protection, and a resilient human-in-the-loop approval workflow that survives restarts.

![Java 21](https://img.shields.io/badge/Java-21-blue)
![Spring Boot 4.2](https://img.shields.io/badge/Spring_Boot-4.2-brightgreen)
![Spring AI 2.1](https://img.shields.io/badge/Spring_AI-2.1-6DB33F?logo=spring&logoColor=white)
![Spring AI Agent 0.8](https://img.shields.io/badge/Spring_AI_Agent-0.8.0-orange)
![Docker](https://img.shields.io/badge/Docker-Ready-2496ED?logo=docker)
![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)

---

## Prerequisites

- **Docker & Docker Compose** (runs the app and PostgreSQL with `pgvector`)
- **Java 21 & Maven** (for local development and running tests)
- **OpenAI API Key** (required only for live AI calls; workflow tests run offline)

---

## Quick Start: Running Locally

### 1. Configure Environment Variables
Create a `.env` file in the project root:
```dotenv
API_KEY=sk-YourSecretApiKeyHere
BASE_URL=https://api.openai.com/v1/
MODEL=gpt-4o-mini

TE_MODEL=classpath:/models/sentence-transformers/all-MiniLM-L6-v2

DB_USERNAME=postgres
DB_PASSWORD=postgres
DB_NAME=complaints_db

APP_BASE_URL=http://localhost:9090
EMAIL_PASSWORD=your-google-app-password
```

### 2. Build and Run with Docker Compose
```bash
docker-compose up --build
```
The API is available at `http://localhost:9090`.

---

## API Usage Examples

### 1. Register & Login
```bash
curl -X POST http://localhost:9090/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name": "Ahmed Mohamed", "email": "ahmed@example.com", "password": "password123"}'

curl -X POST http://localhost:9090/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "ahmed@example.com", "password": "password123"}'
```

### 2. Create a Complaint
```bash
curl -X POST http://localhost:9090/complaints \
  -H "Authorization: Bearer <YOUR_JWT_HERE>" \
  -H "Content-Type: application/json" \
  -d '{
    "subject": "My order has not arrived yet",
    "description": "Order #12345 was placed two weeks ago and tracking has not updated in 5 days."
  }'
```
This saves the complaint, returns `201 Created`, and starts the `GraphAgent` workflow asynchronously.

### 3. Review a Pending Response (Manager / Admin / Employee)
```bash
curl -X POST http://localhost:9090/complaints/responses/review \
  -H "Authorization: Bearer <MANAGER_JWT>" \
  -H "Content-Type: application/json" \
  -d '{"responseId": 1, "action": "APPROVE"}'
```
This resumes the interrupted `GraphAgent` run from its saved checkpoint without re-running AI analysis or response generation.

---

## Architecture & Workflow

The complaint lifecycle is orchestrated by a strongly typed `GraphAgent<Long, ResponseReviewVTO>` with `CheckpointFeature` keyed by `RunIdentification("complaint-" + id, "run-" + id)`:

```mermaid
flowchart TD
    S([POST /complaints]) --> N1["Node 1: analyze\n(ComplaintAnalysisService + RAG)"]
    N1 --> N2["Node 2: generate-response\n(RAG + SensitiveWordsAdvisor + CustomerTools)"]
    N2 -->|LOW/MEDIUM & confidence >= 0.85| N3["Node 3a: auto-approve\n(Approve + Send Email)"]
    N2 -->|Needs Human Review| N4["Node 3b: notify-pending\n(Email Staff & Customer)"]
    N4 --> N5["Node 4: await-approval\n(AgentNodes.interrupt + Checkpoint)"]
    N5 -->|POST /complaints/responses/review| N6["Node 5: finalize-review\n(Approve / Edit / Reject + Email)"]
    N3 --> E([End])
    N6 --> E
```

1. **Analysis (`analyze`):** Classifies category, sentiment, and priority using RAG policy context from `pgvector`.
2. **Response Generation (`generate-response`):** Rewrites the query, retrieves policies and similar complaints, checks prompt safety via `SensitiveWordsAdvisor`, and drafts a response.
3. **Conditional Branching:** Low/medium-priority responses with confidence ≥ `0.85` are auto-approved and emailed immediately; all others notify staff and pause at `AgentNodes.interrupt`.
4. **Durable Resume:** Checkpoints are persisted in PostgreSQL (`agent_checkpoints` JSONB table) via `CheckpointFeature` (`PostgresCheckpointStore`). Even after an application crash or restart, `POST /complaints/responses/review` resumes directly at `finalize-review` without repeating earlier AI calls.

---

## Testing Strategy

- **Offline GraphAgent Tests (`ComplaintWorkflowAgentTest`):** Tests auto-approval, human-in-the-loop pause/restart/resume, and mid-graph crash recovery completely offline without OpenAI API keys.
- **Unit Tests:** Isolated Mockito tests for all service-layer logic.
- **Integration Tests:** Full-stack API and database tests using PostgreSQL / Testcontainers.
