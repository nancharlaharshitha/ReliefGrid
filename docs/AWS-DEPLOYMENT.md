# AWS Deployment Guide — ReliefGrid

This guide deploys ReliefGrid using **EC2**, **RDS PostgreSQL**, **S3**, **SQS**, **SNS**, and **CloudWatch** with **least-privilege IAM** and **zero hardcoded credentials**.

> Replace all placeholder values (`<ACCOUNT_ID>`, `<BUCKET_NAME>`, `<RDS_ENDPOINT>`, etc.) with your real AWS resource identifiers.

## 1. Architecture Summary

- **Frontend**: React/Vite static bundle served via Nginx (on EC2, S3+CloudFront, or AWS Amplify).
- **Backend**: Java 21 Spring Boot JAR/container running on **EC2** behind HTTPS (Nginx + Certbot or ALB).
- **Database**: **Amazon RDS for PostgreSQL 16** in a private subnet; Flyway automatically runs `V1__init_schema.sql` on startup.
- **Storage**: **Amazon S3** (private bucket, server-side encryption SSE-S3, presigned download URLs).
- **Async Events**: **Amazon SQS** (standard queue + Dead Letter Queue `maxReceiveCount=3`).
- **Alerts**: **Amazon SNS** topic with confirmed email/SMS subscriptions for critical emergencies & delivery completion.
- **Observability**: **Amazon CloudWatch** custom metrics (`ReliefGrid` namespace) + ECS structured console logs.

## 2. Manual AWS Resources to Provision

### A. Budget Alert (Do This First)
1. Open **AWS Billing → Budgets → Create budget**.
2. Set a monthly cost budget (e.g., \$10–\$20 for hackathon credits) with email alerts at 50%, 80%, and 100%.

### B. RDS PostgreSQL
1. Create a PostgreSQL 16 instance (`db.t4g.micro` or `db.t3.micro` for hackathon demos).
2. Place in a **private subnet** (`Publicly accessible = No`).
3. Database name: `reliefgrid`, master username: `reliefgrid`.
4. Store password securely (AWS Secrets Manager or SSM Parameter Store).
5. Security Group `sg-rds`: Allow inbound **TCP 5432** **only** from `sg-ec2` (never `0.0.0.0/0`).

### C. S3 Bucket (Evidence & Delivery Proof)
1. Create a bucket (e.g., `reliefgrid-evidence-<unique-id>`) in `ap-south-1`.
2. **Block all public access = ON**.
3. Enable default encryption (SSE-S3) and optional versioning.
4. Configure CORS only if downloading/uploading directly from browser origins.

### D. SQS Queue (+ DLQ)
1. Create DLQ: `reliefgrid-events-dlq` (standard queue).
2. Create main queue: `reliefgrid-events` with Redrive Policy pointing to the DLQ (`maxReceiveCount = 3`).
3. Copy the Queue URL.

### E. SNS Topic (Critical Alerts)
1. Create a standard topic: `reliefgrid-alerts`.
2. Create an **Email subscription** and click the confirmation link in your inbox.
3. Copy the Topic ARN.

### F. IAM Instance Role for EC2
1. Copy [iam-policy-ec2.json](./iam-policy-ec2.json) and replace the bucket, account ID, queue name, and topic name placeholders.
2. Create an IAM policy from that JSON.
3. Create an IAM Role (`ReliefGridEC2Role`) with trusted entity **EC2** and attach that policy.
4. Attach `ReliefGridEC2Role` to your EC2 instance. **Never create IAM access keys or put keys in `.env`.**

### G. EC2 Instance & Security Group
1. Launch Amazon Linux 2023 or Ubuntu 24.04 (`t3.small` recommended for JVM + Nginx).
2. Security Group `sg-ec2`:
   - Inbound `22` (SSH) from **My IP only**
   - Inbound `80` / `443` from `0.0.0.0/0`
   - Outbound: Allow HTTPS (`443`) to AWS APIs and `5432` to `sg-rds`.

## 3. Running Backend & Frontend on EC2

Install Docker (or Java 21 + Nginx) on EC2, then set `/etc/reliefgrid.env`:

```env
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:postgresql://<RDS_ENDPOINT>:5432/reliefgrid?sslmode=require
DB_USERNAME=reliefgrid
DB_PASSWORD=<FROM_SECRETS_MANAGER>
JWT_SECRET=<OUTPUT_OF_openssl_rand_-base64_48>
CORS_ALLOWED_ORIGINS=https://your-domain.example.com
SEED_DEMO_DATA=false
AWS_ENABLED=true
AWS_REGION=ap-south-1
AWS_S3_BUCKET=<BUCKET_NAME>
AWS_SQS_QUEUE_URL=<QUEUE_URL>
AWS_SNS_TOPIC_ARN=<TOPIC_ARN>
CLOUDWATCH_ENABLED=true
CLOUDWATCH_NAMESPACE=ReliefGrid
```

Build and start using the Dockerfiles in `backend/` and `frontend/`:

```bash
cd backend
docker build -t reliefgrid-backend:latest .
docker run -d --name reliefgrid-backend --env-file /etc/reliefgrid.env -p 8080:8080 --restart unless-stopped reliefgrid-backend:latest
```

Verify health:
```bash
curl http://localhost:8080/actuator/health
```

## 4. CloudWatch Alarms (Recommended)
Create alarms on:
- `ReliefGrid` → `UnmetDemandUnits` > threshold
- `AWS/RDS` → `FreeStorageSpace` low / `CPUUtilization` > 80%
- `AWS/EC2` → `StatusCheckFailed` >= 1
- `AWS/SQS` → `ApproximateNumberOfMessagesVisible` on `reliefgrid-events-dlq` >= 1

## 5. Production Security Checklist
- `SEED_DEMO_DATA=false` (never enable demo accounts in prod)
- Strong unique `JWT_SECRET` (≥32 random bytes)
- HTTPS enabled (ACM + ALB or Nginx + Let's Encrypt)
- Automated RDS backups enabled
- Regular review of CloudWatch logs & `audit_logs` table
