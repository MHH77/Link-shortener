alter table owner_workspace add column owner_id uuid references account(id);
alter table owner_workspace add column name varchar(80) default 'Workspace' not null;
alter table owner_workspace alter column key_hash drop not null;
alter table owner_workspace add constraint workspace_access check (owner_id is not null or key_hash is not null);
create index workspace_owner_page on owner_workspace(owner_id,id);
