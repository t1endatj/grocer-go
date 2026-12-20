# Sơ đồ Kiến trúc Hệ thống (System Architecture)

> **Nguồn đối chiếu:** `app/build.gradle`, `RemoteActions.java`, `ServerImageStorageProvider.java`, `Server.java`, `backend/compose.yml`.

```mermaid
flowchart TB
    subgraph Client ["Android App (Java 11 / XML Native / OSMDroid)"]
        UI["UI Layer\n(Customer, Seller, Driver, Admin Screens)"]
        Domain["Domain & Local Mode\n(DemoStore, DemoOrders, DemoWallet, MarketData)"]
        Sync["RemoteActions + HTTP Polling (4s)\n+ ServerImageStorageProvider"]
        UI --> Domain
        Domain --> Sync
    end

    subgraph Backend ["Backend Server (Java 21 · Port 18087/18088)"]
        HTTP["HttpServer (Server.java)\nREST API JSON"]
        Auth["Auth & Session\nBearer Token + Role Guard"]
        Logic["Business Engine\nDispatch, Settlement, Idempotency"]
        MediaAPI["Media Endpoint\nPOST/GET /v1/media/{id}"]
        HTTP --> Auth
        Auth --> Logic
        HTTP --> MediaAPI
    end

    subgraph Storage ["PostgreSQL 16"]
        Tables["Relational + JSONB\n(account_state, api_sessions, domain_state,\norder_records, command_receipts, media, audit_events)"]
    end

    Sync -- "POST /v1/auth\nPOST /v1/commands (idempotent)\nGET /v1/state (every 4s)" --> HTTP
    Sync -- "POST/GET /v1/media (JPEG/PNG)" --> MediaAPI
    Logic -- "JDBC Transactions\n(FOR UPDATE / Row Lock)" --> Tables
    MediaAPI -- "BYTEA + Owner/Role ACL" --> Tables
```
