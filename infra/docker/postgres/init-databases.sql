-- Executado pelo PostgreSQL apenas na PRIMEIRA inicialização do volume.
-- Database per service: cada microsserviço tem seu próprio banco e só acessa o seu.
-- (Num ambiente real, cada serviço teria também seu próprio usuário com permissões só no próprio banco.)
CREATE DATABASE auth_db;
CREATE DATABASE account_db;
CREATE DATABASE payment_db;
CREATE DATABASE transaction_db;
CREATE DATABASE notification_db;
