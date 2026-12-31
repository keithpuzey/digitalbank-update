-- Messages from visitors who are not signed in (Contact us page): who they say they are and the address they came from.
ALTER TABLE platform_admin_message ADD contact_name VARCHAR(100);
ALTER TABLE platform_admin_message ADD contact_email VARCHAR(150);
ALTER TABLE platform_admin_message ADD ip VARCHAR(64);
