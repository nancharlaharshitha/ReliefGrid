# ReliefGrid API Reference

Base URL: `http://localhost:8080/api`

All endpoints except `/api/health`, `/api/auth/register`, `/api/auth/login`, `/actuator/health`, and `/actuator/info` require:
```
Authorization: Bearer <JWT_TOKEN>
```

## Authentication
| Method | Endpoint | Roles | Purpose |
|---|---|---|---|
| POST | `/api/auth/register` | Public | Register as `NGO`, `WAREHOUSE_MANAGER`, or `COORDINATOR` |
| POST | `/api/auth/login` | Public | Obtain JWT bearer token |
| GET | `/api/auth/me` | Authenticated | Current user profile |

## Emergencies & Requests
| Method | Endpoint | Roles | Purpose |
|---|---|---|---|
| GET | `/api/emergencies` | Any | List emergencies (newest first) |
| POST | `/api/emergencies` | NGO, Coordinator | Register emergency (with optional `latitude`/`longitude`) |
| PATCH | `/api/emergencies/{id}/status` | Coordinator | Update status (`ACTIVE`, `CONTAINED`, `RESOLVED`, `CLOSED`) |
| GET | `/api/requests` | Any | List requests with `grossShortage`, `fulfilledQuantity`, `shortage` |
| POST | `/api/requests` | NGO, Coordinator | Submit resource request |
| PATCH | `/api/requests/{id}/status` | Coordinator | Update status (rejects blocked if already fulfilled) |

## Warehouses & Inventory
| Method | Endpoint | Roles | Purpose |
|---|---|---|---|
| GET | `/api/warehouses` | Any | List warehouses |
| POST | `/api/warehouses` | Warehouse Manager, Coordinator | Create warehouse with dispatch/transport caps & range |
| GET | `/api/inventory` | Any | List inventory position |
| POST | `/api/inventory` | Warehouse Manager, Coordinator | Add stock (normalized case-insensitive upsert) |
| PATCH | `/api/inventory/{id}/adjust` | Warehouse Manager, Coordinator | Record restock or damaged stock adjustments |

## Allocation Engine & Approvals
| Method | Endpoint | Roles | Purpose |
|---|---|---|---|
| POST | `/api/allocations/generate` | Coordinator | Run constraint-aware engine + FCFS baseline & persist `AllocationRun` |
| GET | `/api/allocations` | Any | List recommendations and historical allocations |
| GET | `/api/allocations/runs` | Any | Persisted FCFS vs Priority-aware run history |
| POST | `/api/allocations/{id}/approve` | Coordinator | Lock & reserve stock + update request fulfillment |
| POST | `/api/allocations/{id}/reject` | Coordinator | Reject a `RECOMMENDED` allocation |
| POST | `/api/allocations/{id}/cancel` | Coordinator | Cancel an `APPROVED` allocation (if not dispatched) & release stock |

## Shipments (Strict State Machine)
Allowed sequential transitions: `READY_FOR_DISPATCH → DISPATCHED → IN_TRANSIT → DELIVERED`

| Method | Endpoint | Roles | Purpose |
|---|---|---|---|
| GET | `/api/shipments` | Any | List shipments |
| POST | `/api/shipments` | Warehouse Manager, Coordinator | Create shipment from approved allocation (`allocationId`, `vehicleRef`, `driverName`) |
| PATCH | `/api/shipments/{id}/status` | Warehouse Manager, Coordinator | Advance shipment status; deducts `reservedQuantity` once on `DISPATCHED` |

## Attachments (S3 / Local Fallback), Audit & Events
| Method | Endpoint | Roles | Purpose |
|---|---|---|---|
| POST | `/api/attachments` | Any authenticated | Upload multipart evidence (`entityType=EMERGENCY|SHIPMENT`, `entityId`, `file`) |
| GET | `/api/attachments` | Any authenticated | List attachments with presigned S3 URL or local download endpoint |
| GET | `/api/attachments/{id}/download` | Any authenticated | Download local fallback file |
| GET | `/api/audit-logs` | Coordinator | View recent immutable audit trail |
| GET | `/api/events` | Coordinator | View SQS/SNS event outbox records |
| GET | `/api/system/status` | Any authenticated | View active AWS service flags |
