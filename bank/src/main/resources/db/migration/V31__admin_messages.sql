-- Messages that signed-in users send to the administrators (avatar menu, Notify admins), and what an administrator did with them.
CREATE TABLE platform_admin_message (
    id ${pk}, username VARCHAR(100) NOT NULL, subject VARCHAR(120) NOT NULL, body VARCHAR(1000) NOT NULL,
    created_at ${ts} NOT NULL, status VARCHAR(10) NOT NULL, handled_by VARCHAR(100), handled_at ${ts}
);
