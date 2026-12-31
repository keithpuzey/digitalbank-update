-- Who asked for My demo (the personal custom-demo settings), with the Perforce email given, and what an administrator decided.
-- The role itself is ROLE_MYDEMO; this table keeps the request, the email and the decision.
CREATE TABLE platform_my_demo_access (
    username VARCHAR(100) NOT NULL PRIMARY KEY,
    perforce_email VARCHAR(200),
    status VARCHAR(12) NOT NULL,
    requested_at ${ts}, decided_at ${ts}, decided_by VARCHAR(100)
);
