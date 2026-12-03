-- Esquema base de la caja instalada (SQLite, perfil edge).
-- Generado desde las entidades JPA. Las tablas que genera la caja usan AUTOINCREMENT para
-- poder arrancar sus IDs en el rango del nodo (ver EdgeLocalStore.prepareIdRanges).
-- REGLA: todo cambio en una entidad necesita su migración V<n>__*.sql aquí (Hibernate valida al arrancar).

CREATE TABLE cash_inflows (id integer primary key autoincrement, amount numeric(10,2) not null, created_at timestamp not null, description varchar(255), cash_session_id bigint, order_id bigint not null);

CREATE TABLE cash_openings (id integer primary key autoincrement, closed_at timestamp, closing_amount numeric(10,2), difference numeric(10,2), initial_amount numeric(10,2) not null, is_active boolean not null, opened_at timestamp not null, system_balance numeric(10,2), cash_register_id bigint);

CREATE TABLE cash_outflows (id integer primary key autoincrement, amount numeric(10,2) not null, created_at timestamp not null, description varchar(255), cash_session_id bigint, order_id bigint, reason_id bigint not null);

CREATE TABLE cash_register (id integer, balance numeric(10,2) not null, created_at timestamp not null, name VARCHAR(120), serie_boleta varchar(4) unique, serie_factura varchar(4) unique, serie_recibo varchar(4) unique, updated_at timestamp not null, sede_id bigint, primary key (id));

CREATE TABLE categories (id integer, created_at timestamp not null, description varchar(255), is_active boolean not null, name varchar(255) not null, updated_at timestamp not null, sede_id bigint, primary key (id));

CREATE TABLE clientes (id integer primary key autoincrement, created_at timestamp not null, direccion varchar(255), doc_type varchar(2) not null, email varchar(255), nombre varchar(255) not null, notas varchar(1000), numero varchar(20) not null, telefono varchar(30), telefono2 varchar(30), updated_at timestamp not null, sede_id bigint not null);

CREATE TABLE comprobante_series (id integer primary key autoincrement, serie varchar(4) not null, tipo_doc varchar(20) not null check ((tipo_doc in ('RECIBO','BOLETA','FACTURA'))), ultimo_numero integer not null);

CREATE TABLE comprobantes (id integer primary key autoincrement, cdr_path varchar(255), cliente_nombre varchar(255), cliente_numero varchar(20), cliente_tipo_doc varchar(2), codigo_sunat varchar(20), correlativo integer not null, created_at timestamp not null, descripcion_sunat varchar(1000), enviado_sunat_at timestamp, estado varchar(30) not null check ((estado in ('RECIBO_INTERNO','PENDIENTE_SUNAT','PENDIENTE_RESUMEN','ENVIADO_RESUMEN','ACEPTADO','RECHAZADO','ANULACION_PENDIENTE','ANULACION_RECHAZADA','ANULADO'))), fecha_emision date not null, hash_xml varchar(255), igv numeric(10,2) not null, serie varchar(4) not null, subtotal numeric(10,2) not null, tipo_doc varchar(20) not null check ((tipo_doc in ('RECIBO','BOLETA','FACTURA'))), total numeric(10,2) not null, updated_at timestamp not null, xml_path varchar(255), anulacion_envio_id bigint, envio_id bigint, order_id bigint not null unique, sede_id bigint);

CREATE TABLE notifications (id integer, created_at timestamp not null, is_read boolean not null, link varchar(255), message TEXT not null, title varchar(255) not null, type varchar(255) not null check ((type in ('INFO','WARNING','ALERT','SUCCESS'))), user_id bigint not null, primary key (id));

CREATE TABLE order_items (id integer primary key autoincrement, created_at timestamp not null, purchase_price numeric(10,2), purchase_price_estimated boolean, quantity integer not null, unit_price numeric(10,2) not null, updated_at timestamp not null, order_id bigint not null, product_id bigint not null);

CREATE TABLE orders (id integer primary key autoincrement, created_at timestamp not null, status varchar(255) not null check ((status in ('PENDING','PAID','SHIPPED','DELIVERED','CANCELLED'))), total numeric(10,2) not null, updated_at timestamp not null, cash_register_id bigint, sede_id bigint, user_id bigint not null);

CREATE TABLE outflow_reasons (id integer, created_at timestamp not null, description varchar(255), is_active boolean not null, name varchar(255) not null unique, updated_at timestamp not null, primary key (id));

CREATE TABLE payments (id integer primary key autoincrement, amount numeric(10,2) not null, created_at timestamp not null, method varchar(255) not null check ((method in ('YAPE','PLIN','CASH','TRANSFER','CARD'))), paid_at timestamp, status varchar(255) not null check ((status in ('PENDING','COMPLETED','FAILED'))), updated_at timestamp not null, order_id bigint not null);

CREATE TABLE permissions (id integer, action varchar(255) not null, created_at timestamp not null, description varchar(255), module varchar(255) not null, name varchar(255) not null unique, updated_at timestamp not null, primary key (id));

CREATE TABLE product_images (id integer, created_at timestamp not null, is_main boolean not null, updated_at timestamp not null, url varchar(255) not null, product_id bigint not null, primary key (id));

CREATE TABLE products (id integer, created_at timestamp not null, discount_end timestamp, discount_percentage numeric(5,2), discount_start timestamp, is_active boolean, is_featured boolean, min_stock integer, name varchar(255) not null, purchase_price numeric(10,2) not null, sale_price numeric(10,2) not null, sku varchar(255), stock integer not null, total_sold bigint, updated_at timestamp not null, category_id bigint, sede_id bigint, primary key (id));

CREATE TABLE role_permissions (role_id bigint not null, permission_id bigint not null, primary key (role_id, permission_id));

CREATE TABLE roles (id integer, created_at timestamp not null, description varchar(255), is_active boolean not null, name varchar(255) not null unique, updated_at timestamp not null, primary key (id));

CREATE TABLE sedes (id integer, codigo_establecimiento varchar(4) not null, created_at timestamp not null, direccion varchar(255), is_active boolean not null, nombre varchar(120) not null unique, telefono varchar(40), updated_at timestamp not null, primary key (id));

CREATE TABLE shipping_addresses (id integer primary key autoincrement, address varchar(255), city varchar(255), created_at timestamp not null, full_name varchar(255) not null, phone varchar(255), updated_at timestamp not null, order_id bigint not null unique);

CREATE TABLE stock_movements (id integer primary key autoincrement, created_at timestamp not null, quantity integer not null, reason varchar(255) not null, total numeric(10,2), type varchar(255) not null check ((type in ('INPUT','OUTPUT'))), unit_cost numeric(10,2), product_id bigint not null, user_id bigint);

CREATE TABLE store_config (id bigint not null, logo_url varchar(255), printer_ip varchar(255), printer_name varchar(255), printer_port integer, printer_type varchar(255), store_address varchar(255), store_name varchar(255) not null, store_ruc varchar(255), updated_at timestamp not null, primary key (id));

CREATE TABLE sunat_envios (id integer, cdr_path varchar(255), codigo_sunat varchar(20), correlativo integer not null, created_at timestamp not null, descripcion_sunat varchar(1000), estado varchar(20) not null check ((estado in ('ENVIADO','ACEPTADO','RECHAZADO'))), fecha_envio date not null, fecha_generacion date, grupo varchar(2) not null, nombre varchar(255), ticket varchar(255), tipo varchar(30) not null check ((tipo in ('RESUMEN','ANULACION_BOLETAS','BAJA'))), updated_at timestamp not null, xml_path varchar(255), sede_id bigint, primary key (id));

CREATE TABLE sync_nodes (id integer, cash_register_id bigint not null, created_at timestamp not null, device_name varchar(120), events_applied bigint not null, is_active boolean not null, last_seen_at timestamp, registered_by varchar(255), sede_id bigint not null, token_hash varchar(64) not null, primary key (id));

CREATE TABLE users (id integer, avatar_url varchar(255), created_at timestamp not null, email varchar(255) not null unique, google_id varchar(255) unique, is_active boolean not null, name varchar(255) not null, password varchar(255), token_version BIGINT NOT NULL DEFAULT 0 not null, updated_at timestamp not null, role_id bigint, sede_id bigint, primary key (id));

CREATE TABLE sync_state (k TEXT PRIMARY KEY, v TEXT);

CREATE TABLE sync_outbox (
    seq INTEGER PRIMARY KEY AUTOINCREMENT,
    tbl TEXT NOT NULL,
    row_id INTEGER NOT NULL,
    op TEXT NOT NULL,
    created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%f', 'now')));

-- Claves naturales que usa la sincronización (Hibernate no crea estos UNIQUE en SQLite).
CREATE UNIQUE INDEX ux_edge_clientes_doc ON clientes (sede_id, doc_type, numero);
CREATE UNIQUE INDEX ux_edge_comprobante_series ON comprobante_series (tipo_doc, serie);
