-- V5: System Roles and Permissions Matrix

INSERT INTO roles (code, name, description) VALUES
('OWNER', 'Owner', 'Full organization and multi-branch access'),
('MANAGER', 'Branch Manager', 'Branch operations, assignments, approvals, inventory, and branch reports'),
('RECEPTIONIST', 'Receptionist', 'Customer & vehicle intake, appointments, job cards, estimates, wash bookings'),
('MECHANIC', 'Mechanic', 'Assigned job cards, inspections, diagnosis, repairs, part requests'),
('CASHIER', 'Cashier', 'Estimates review, GST invoicing, payments, receipts, outstanding balances'),
('WASHER', 'Washer', 'Assigned wash queue execution and status updates');

INSERT INTO permissions (code, module, description) VALUES
('ORG_MANAGE', 'organization', 'Manage organization profile and tax settings'),
('BRANCH_MANAGE', 'branch', 'Create and manage branches'),
('EMPLOYEE_MANAGE', 'identity', 'Manage employees, roles, and branch assignments'),
('CATALOG_MANAGE', 'service-catalog', 'Configure vehicle catalog, services, wash services, and taxes'),
('CUSTOMER_READ', 'customer', 'View customer profiles and history'),
('CUSTOMER_WRITE', 'customer', 'Create and update customers and consents'),
('VEHICLE_READ', 'vehicle', 'View vehicles and longitudinal service history'),
('VEHICLE_WRITE', 'vehicle', 'Register and update vehicles'),
('VEHICLE_SENSITIVE_VIEW', 'vehicle', 'View unmasked VIN and engine numbers'),
('JOBCARD_CREATE', 'job-card', 'Create job cards and record intake complaints'),
('JOBCARD_READ', 'job-card', 'View job cards'),
('JOBCARD_UPDATE', 'job-card', 'Update job card status and assign mechanics'),
('DIAGNOSIS_WRITE', 'diagnosis', 'Record inspections and versioned diagnoses'),
('REPAIR_WRITE', 'repair', 'Record repairs, parts consumed, labour, and quality notes'),
('WASH_READ', 'wash-management', 'View wash queue and bookings'),
('WASH_MANAGE', 'wash-management', 'Create wash bookings, assign washers, and update wash status'),
('INVENTORY_READ', 'inventory', 'View spare parts and branch stock'),
('INVENTORY_WRITE', 'inventory', 'Record stock purchases, adjustments, and transfers'),
('ESTIMATE_MANAGE', 'billing', 'Create, update, and approve estimates'),
('INVOICE_READ', 'billing', 'View invoices'),
('INVOICE_ISSUE', 'billing', 'Issue, cancel, and credit-note invoices'),
('PAYMENT_RECORD', 'payment', 'Record payments and refunds'),
('EXPENSE_READ', 'expense', 'View operating expenses'),
('EXPENSE_WRITE', 'expense', 'Record and approve operating expenses'),
('APPOINTMENT_MANAGE', 'appointment', 'Create and manage appointments and reminders'),
('REPORT_VIEW_OPS', 'reporting', 'View operational dashboard and job/wash metrics'),
('REPORT_VIEW_FINANCIAL', 'reporting', 'View revenue, payments, profit, and financial reports'),
('AUDIT_VIEW', 'audit', 'View immutable audit logs');

-- OWNER: All permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p WHERE r.code = 'OWNER';

-- MANAGER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.code = 'MANAGER' AND p.code IN (
    'EMPLOYEE_MANAGE', 'CATALOG_MANAGE',
    'CUSTOMER_READ', 'CUSTOMER_WRITE', 'VEHICLE_READ', 'VEHICLE_WRITE', 'VEHICLE_SENSITIVE_VIEW',
    'JOBCARD_CREATE', 'JOBCARD_READ', 'JOBCARD_UPDATE', 'DIAGNOSIS_WRITE', 'REPAIR_WRITE',
    'WASH_READ', 'WASH_MANAGE', 'INVENTORY_READ', 'INVENTORY_WRITE',
    'ESTIMATE_MANAGE', 'INVOICE_READ', 'INVOICE_ISSUE', 'PAYMENT_RECORD',
    'EXPENSE_READ', 'EXPENSE_WRITE', 'APPOINTMENT_MANAGE',
    'REPORT_VIEW_OPS', 'REPORT_VIEW_FINANCIAL'
);

-- RECEPTIONIST
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.code = 'RECEPTIONIST' AND p.code IN (
    'CUSTOMER_READ', 'CUSTOMER_WRITE', 'VEHICLE_READ', 'VEHICLE_WRITE', 'VEHICLE_SENSITIVE_VIEW',
    'JOBCARD_CREATE', 'JOBCARD_READ', 'JOBCARD_UPDATE',
    'WASH_READ', 'WASH_MANAGE', 'INVENTORY_READ',
    'ESTIMATE_MANAGE', 'APPOINTMENT_MANAGE', 'REPORT_VIEW_OPS'
);

-- MECHANIC (Explicitly NO financial reports, invoices, payments, expenses, or unmasked VIN)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.code = 'MECHANIC' AND p.code IN (
    'CUSTOMER_READ', 'VEHICLE_READ',
    'JOBCARD_READ', 'JOBCARD_UPDATE', 'DIAGNOSIS_WRITE', 'REPAIR_WRITE',
    'INVENTORY_READ', 'REPORT_VIEW_OPS'
);

-- CASHIER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.code = 'CASHIER' AND p.code IN (
    'CUSTOMER_READ', 'VEHICLE_READ', 'JOBCARD_READ',
    'WASH_READ', 'ESTIMATE_MANAGE', 'INVOICE_READ', 'INVOICE_ISSUE', 'PAYMENT_RECORD',
    'REPORT_VIEW_OPS', 'REPORT_VIEW_FINANCIAL'
);

-- WASHER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r, permissions p
WHERE r.code = 'WASHER' AND p.code IN (
    'VEHICLE_READ', 'WASH_READ', 'WASH_MANAGE'
);
