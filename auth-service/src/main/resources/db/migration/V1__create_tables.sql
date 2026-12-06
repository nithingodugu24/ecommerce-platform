create table users(id uuid primary key,email varchar(255) not null unique,password_hash varchar(255) not null,role varchar(255) not null,status varchar(255) not null,created_at timestamp not null);
create table refresh_tokens(token_id varchar(255) primary key,token_hash varchar(255) not null,user_id uuid references users(id),expiry timestamp with time zone,revoked boolean not null);
create index refresh_user_idx on refresh_tokens(user_id);
