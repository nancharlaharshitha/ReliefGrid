# ReliefGrid — Intelligent Emergency Resource Allocation System

A full-stack hackathon platform built with **Java 21**, **Spring Boot 3.4.5**, **Spring Security + JWT**, **PostgreSQL 16 + Flyway**, **React 18 + Vite**, **Recharts**, and **AWS SDK v2** (S3, SQS, SNS, CloudWatch).

> **Note:** Use synthetic/demo data only. Allocation recommendations support human-in-the-loop coordinator approval.

## Key Capabilities

- **Role-Based Authentication (JWT + BCrypt)**: Separate access for `NGO`, `WAREHOUSE_MANAGER`, and `COORDINATOR`.
- **Constraint-Aware Allocation Engine**: Ranks requests by urgency, shortage ratio, affected population, and deadline pressure. Enforces available stock, warehouse `dispatchCapacityPerRun`, `transportCapacityPerRun`, Haversine distance radius, and ETA-vs-deadline feasibility.
- **FCFS Baseline Comparison**: Evaluates the exact same stock, capacity, and feasibility constraints in strict First-Come-First-Served order and persists run comparisons (critical fulfillment, weighted urgency score, deadline feasibility, skipped infeasible routes).
- **Concurrency & Transaction Safety**: `@Version` optimistic locking, consistent-order `PESSIMISTIC_WRITE` row locks (`Allocation → ResourceRequest → Inventory`), DB unique constraints on `shipments.allocation_id` and `inventory(warehouse_id, resource_type_key)`, preventing duplicate reservations and over-allocation.
- **Strict Shipment State Machine**: Sequential transitions only (`READY_FOR_DISPATCH → DISPATCHED → IN_TRANSIT → DELIVERED`) with exactly-once stock deduction on dispatch.
- **Evidence Uploads & Cloud Events**: AWS SDK v2 using `DefaultCredentialsProvider` (EC2 IAM Role, zero hardcoded keys) for S3 presigned URLs, SQS event dispatch, SNS alerts, and CloudWatch metrics — with clean local fallbacks when `AWS_ENABLED=false`.
- **Audit Trail & Dashboard**: Responsive React operations dashboard with interactive Recharts comparison charts, search/filtering, shipment creation modal, inventory adjustments, attachment uploads, and coordinator audit/event logs.

## Requirements

- Java 21 (recommended; also compatible with compiling `release 21` on newer JDKs)
- Maven 3.9+
- Node.js 20+
- Docker Desktop (or PostgreSQL 16 server)

## Quick Start (PostgreSQL + Docker)

1. Start PostgreSQL:
   ```bash
   docker compose up -d
   ```
2. Start Backend (`dev` profile seeds synthetic demo accounts & scenario):
   ```bash
   cd backend
   mvn spring-boot:run -Dspring-boot.run.profiles=dev
   ```
3. Start Frontend:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
4. Open `http://localhost:5173`.

## Quick Start (Offline Local Demo — No Docker / PostgreSQL Needed)

If PostgreSQL/Docker is not installed locally, activate the opt-in `local-h2` profile (keeps H2 out of production builds):
```bash
cd backend
mvn spring-boot:run -Plocal-h2 -Dspring-boot.run.profiles=local-h2
```

### Seeded Demo Accounts (only when `SEED_DEMO_DATA=true` / `dev` / `local-h2`)
- **Coordinator**: `coordinator@reliefgrid.demo` / `DemoPass#123`
- **Warehouse Manager**: `warehouse@reliefgrid.demo` / `DemoPass#123`
- **NGO Officer**: `ngo@reliefgrid.demo` / `DemoPass#123`

> Demo seeding is **always disabled** in `prod`.

## Documentation

- [API Reference](docs/API.md)
- [AWS Deployment Guide](docs/AWS-DEPLOYMENT.md)
- [EC2 Least-Privilege IAM Policy](docs/iam-policy-ec2.json)
- [Environment Variables Template](.env.example)

## Running Automated Tests

```bash
cd backend
mvn test
```
Tests run against Flyway migrations + H2 in PostgreSQL compatibility mode, covering auth/RBAC, Haversine & priority scoring, dispatch/transport/feasibility constraints, FCFS comparison, multi-threaded concurrent approval locking, and the full shipment lifecycle.
