-- ============================================================
-- ShelfWise ERP - Hash seeded demo user passwords with BCrypt
-- ============================================================

UPDATE users SET password = '$2a$10$qqjE2sQoLYlJY3rUduDVxevPSm7rwOHC/7OIcAsc/pH7Hwi2ZbHvq' WHERE username = 'admin' AND password = 'admin123';
UPDATE users SET password = '$2a$10$X6S.g9d7goFlLr8MYK.M/.JCIPwh8yu/K9MlsLvAj5OQs0N6MCxM.' WHERE username = 'manager' AND password = 'manager123';
UPDATE users SET password = '$2a$10$ZTXF5SfS7TGJVMVMmAa3MuCKyh.7qV3Om8n2PL6p6Wyl069kcDrai' WHERE username = 'analyst' AND password = 'analyst123';
UPDATE users SET password = '$2a$10$9wUHbzALxfjx9SXRZGTR6uNLpvmnE6I96M1ij76Vy8tdRAvMIyv0.' WHERE username = 'clerk' AND password = 'clerk123';
