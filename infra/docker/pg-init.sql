-- ============================================================
-- 词伴 WordBuddy - PostgreSQL 初始化脚本
-- 12 个微服务独立数据库 + 应用角色 wordbuddy
-- 生产环境使用 Patroni 高可用集群，本脚本仅用于本地开发初始化
-- 挂载点: /docker-entrypoint-initdb.d/pg-init.sql
-- ============================================================

-- 应用角色（如不存在则创建）
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'wordbuddy') THEN
        CREATE ROLE wordbuddy WITH LOGIN PASSWORD 'ChangeMe_WordBuddy_Dev_2024';
    END IF;
END
$$;

ALTER ROLE wordbuddy WITH LOGIN PASSWORD 'ChangeMe_WordBuddy_Dev_2024';

-- 12 个微服务独立库
CREATE DATABASE wordbuddy_auth            OWNER postgres;
CREATE DATABASE wordbuddy_user            OWNER postgres;
CREATE DATABASE wordbuddy_word            OWNER postgres;
CREATE DATABASE wordbuddy_learning        OWNER postgres;
CREATE DATABASE wordbuddy_review          OWNER postgres;
CREATE DATABASE wordbuddy_statistics      OWNER postgres;
CREATE DATABASE wordbuddy_recommendation  OWNER postgres;
CREATE DATABASE wordbuddy_notification    OWNER postgres;
CREATE DATABASE wordbuddy_gamification    OWNER postgres;
CREATE DATABASE wordbuddy_audit           OWNER postgres;
CREATE DATABASE wordbuddy_search          OWNER postgres;
CREATE DATABASE wordbuddy_monitor         OWNER postgres;

-- 授予 wordbuddy 角色对所有库的访问权限
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_auth           TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_user           TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_word           TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_learning       TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_review         TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_statistics     TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_recommendation TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_notification   TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_gamification   TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_audit          TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_search         TO wordbuddy;
GRANT ALL PRIVILEGES ON DATABASE wordbuddy_monitor        TO wordbuddy;

-- 为每个库设置默认权限与 schema（public）授权
DO $$
DECLARE
    db_name TEXT;
    dbs TEXT[] := ARRAY[
        'wordbuddy_auth','wordbuddy_user','wordbuddy_word','wordbuddy_learning',
        'wordbuddy_review','wordbuddy_statistics','wordbuddy_recommendation',
        'wordbuddy_notification','wordbuddy_gamification','wordbuddy_audit',
        'wordbuddy_search','wordbuddy_monitor'
    ];
BEGIN
    FOREACH db_name IN ARRAY dbs LOOP
        EXECUTE format('GRANT ALL ON SCHEMA public TO wordbuddy IN DATABASE %I', db_name);
        EXECUTE format('ALTER DATABASE %I SET timezone TO %L', db_name, 'Asia/Shanghai');
    END LOOP;
END
$$;

-- 生产环境说明:
-- 1. 生产使用 Patroni + pgBouncer 实现高可用与连接池
-- 2. 每个库使用独立 schema 隔离，开启 row-level security 满足等保要求
-- 3. 审计库 wordbuddy_audit 开启 pgaudit 扩展，全量记录 DDL/DML
-- 4. 定期 pg_basebackup + WAL 归档到 MinIO/S3 实现异地备份
