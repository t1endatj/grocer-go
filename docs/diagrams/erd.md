# ERD — Cơ sở dữ liệu PostgreSQL GrocerGo

> **Nguồn đối chiếu:** `backend/migrations/001_initial.sql`, `backend/src/main/java/com/example/grocergo/backend/Server.java`, và kết quả `\d+` trên PostgreSQL 16 (`docs/qa-evidence/pg-tables-detail.txt`).
>
> **Lưu ý kiến trúc:** GrocerGo lưu dữ liệu nghiệp vụ cốt lõi theo mô hình **Hybrid Relational + JSONB Document**:
> - Các bảng quan hệ (`account_state`, `api_sessions`, `command_receipts`, `media`) liên kết khóa ngoại theo `phone` (`varchar(10)`).
> - Dữ liệu đơn hàng (`order_records.document`), hồ sơ cá nhân (`account_state.personal`), và trạng thái dùng chung (`domain_state.shared`, `domain_state.admin`) được lưu dưới dạng `jsonb`.

```mermaid
erDiagram
    account_state {
        varchar_10 phone PK "CHECK ^0[0-9]{9}$"
        jsonb personal "NOT NULL DEFAULT '{}'"
        timestamptz created_at "NOT NULL DEFAULT now()"
    }

    api_sessions {
        varchar_64 token_hash PK "SHA-256 token"
        varchar_10 phone FK "REFERENCES account_state(phone)"
        timestamptz expires_at "NOT NULL DEFAULT now() + 7 days"
    }

    command_receipts {
        varchar_10 phone PK,FK "REFERENCES account_state(phone)"
        uuid request_id PK "Idempotency key"
        varchar_64 request_hash "NOT NULL"
        jsonb result "NOT NULL"
        timestamptz created_at "NOT NULL DEFAULT now()"
    }

    media {
        uuid id PK
        varchar_10 owner_phone FK "REFERENCES account_state(phone)"
        varchar_16 category "SCALE|HANDOVER|COMPLAINT|AVATAR|COVER|PRODUCT"
        varchar_32 mime "image/jpeg|image/png"
        bytea content "1B .. 1.5MB"
        timestamptz created_at "NOT NULL DEFAULT now()"
        varchar_64 sha256 "Checksum"
    }

    order_records {
        integer number PK "Mã đơn hàng"
        text customer_phone "NOT NULL (logic FK -> account_state.phone)"
        text stage "NOT NULL (PLACED..DELIVERED|CANCELLED)"
        jsonb document "NOT NULL (Order, Lines, Stops, Photos, Quote)"
    }

    domain_state {
        integer id PK "CHECK id = 1 (Singleton)"
        jsonb shared "NOT NULL (listings, topUps, reviews)"
        jsonb admin "NOT NULL (partners, areas, fees, alerts)"
        bigint revision "NOT NULL DEFAULT 0"
        timestamptz updated_at "NOT NULL DEFAULT now()"
    }

    audit_events {
        bigint id PK "SERIAL audit_events_id_seq"
        text phone "NOT NULL"
        text operation "NOT NULL"
        timestamptz created_at "NOT NULL DEFAULT now()"
    }

    schema_migrations {
        text name PK
        timestamptz applied_at "NOT NULL DEFAULT now()"
    }

    account_state ||--o{ api_sessions : "has sessions"
    account_state ||--o{ command_receipts : "has idempotency receipts"
    account_state ||--o{ media : "owns uploaded images"
    account_state ||--o{ order_records : "places (logical customer_phone)"
```
