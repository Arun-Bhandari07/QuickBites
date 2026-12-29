insert into user_role (role, description, created_at, updated_at, created_by, updated_by)
select code, label, current_timestamp, current_timestamp, 'system', 'system' from (values
    ('ROLE_ADMIN','Administrator'), ('ROLE_CUSTOMER','Customer'), ('ROLE_RESTAURANT_STAFF','Kitchen staff')
) as roles(code,label);

insert into permission (name, built_in, created_at, updated_at, created_by, updated_by)
select code, true, current_timestamp, current_timestamp, 'system', 'system' from (values
    ('USER_READ'), ('USER_CREATE'), ('USER_UPDATE'), ('USER_DELETE'),
    ('FOOD_CREATE'), ('FOOD_UPDATE'), ('FOOD_DELETE'), ('CART_MANAGE'),
    ('ORDER_CREATE'), ('ORDER_READ_OWN'), ('ORDER_CANCEL_OWN'), ('ORDER_READ_ALL'), ('ORDER_UPDATE_STATUS')
) as permissions(code);

insert into role_permissions(role_id, permission_id)
select r.id, p.id from user_role r cross join permission p where
    (r.role = 'ROLE_ADMIN' and p.name in ('USER_READ','USER_CREATE','USER_UPDATE','USER_DELETE',
        'FOOD_CREATE','FOOD_UPDATE','FOOD_DELETE','ORDER_READ_ALL'))
    or (r.role = 'ROLE_CUSTOMER' and p.name in ('CART_MANAGE','ORDER_CREATE','ORDER_READ_OWN','ORDER_CANCEL_OWN'))
    or (r.role = 'ROLE_RESTAURANT_STAFF' and p.name in ('ORDER_READ_ALL','ORDER_UPDATE_STATUS'));
