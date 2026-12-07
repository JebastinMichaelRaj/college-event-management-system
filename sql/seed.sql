-- College Event Management System - demo seed data (mirrors DataSeeder.java)
-- Run on an EMPTY database after the schema exists:
--   mysql -u <user> -p college_events < sql/seed.sql
-- Demo passwords (BCrypt hashes below):  admin = Admin@123, organizer = Organizer@123, students = Student@123
-- The application seeds itself when the users table is empty, so this script is only needed
-- if you create the schema manually and start the app with SEED_ENABLED=false.

INSERT INTO users (id, full_name, email, password, role, enabled, created_at) VALUES
 (1, 'Admin User',     'admin@college.edu',     '$2b$10$OjH0X50XEGKnCTqs0uJOnOWjb44p2vIH0adBQgJka7S3YhoZBLaWe',     'ADMIN',     1, NOW(6)),
 (2, 'Dr. Meera Nair', 'organizer@college.edu', '$2b$10$.Vl4urR0ifSU3O0sqXWc8eGcfwicmYQRoaJ9QLkM0/EjTn89f60YW', 'ORGANIZER', 1, NOW(6)),
 (3, 'Aarav Sharma',   'aarav@college.edu',     '$2b$10$/QT8kq31UO15KydsxY3.b.2wXa4ci3UrCRDGgfO7E7ZVxqeR0n0Xe',   'STUDENT',   1, NOW(6)),
 (4, 'Diya Patel',     'diya@college.edu',      '$2b$10$/QT8kq31UO15KydsxY3.b.2wXa4ci3UrCRDGgfO7E7ZVxqeR0n0Xe',   'STUDENT',   1, NOW(6)),
 (5, 'Rohan Iyer',     'rohan@college.edu',     '$2b$10$/QT8kq31UO15KydsxY3.b.2wXa4ci3UrCRDGgfO7E7ZVxqeR0n0Xe',   'STUDENT',   1, NOW(6));

INSERT INTO events (id, title, description, event_date_time, venue, capacity, category, status,
                    organizer_id, reviewed_by_id, created_at, updated_at, submitted_at, reviewed_at) VALUES
 (1, 'AI and Machine Learning Workshop',
     'A hands-on introduction to machine learning with Python: data preparation, training and evaluating a first model.',
     CURDATE() + INTERVAL 10 DAY + INTERVAL 10 HOUR, 'Seminar Hall A', 40, 'WORKSHOP', 'PUBLISHED',
     2, 1, NOW(6), NOW(6), NOW(6) - INTERVAL 3 DAY, NOW(6) - INTERVAL 2 DAY),
 (2, 'Tech Fest Hackathon 2026',
     'A 24-hour team hackathon. Build something useful, demo it to the judges and win prizes.',
     CURDATE() + INTERVAL 20 DAY + INTERVAL 9 HOUR, 'Main Auditorium', 100, 'TECHNICAL', 'PUBLISHED',
     2, 1, NOW(6), NOW(6), NOW(6) - INTERVAL 3 DAY, NOW(6) - INTERVAL 2 DAY),
 (3, 'Open Mic Night',
     'Music, poetry and stand-up. Only a few performer slots are available.',
     CURDATE() + INTERVAL 15 DAY + INTERVAL 18 HOUR, 'Open Air Theatre', 2, 'CULTURAL', 'PUBLISHED',
     2, 1, NOW(6), NOW(6), NOW(6) - INTERVAL 3 DAY, NOW(6) - INTERVAL 2 DAY),
 (4, 'Python Bootcamp (completed)',
     'A one-day Python bootcamp for first-year students. Attendance has been taken for part of the group.',
     CURDATE() - INTERVAL 7 DAY + INTERVAL 10 HOUR, 'Computer Lab 2', 30, 'WORKSHOP', 'PUBLISHED',
     2, 1, NOW(6), NOW(6), NOW(6) - INTERVAL 10 DAY, NOW(6) - INTERVAL 9 DAY),
 (5, 'Career Guidance Seminar',
     'Industry speakers talk about internships, placements and building a portfolio.',
     CURDATE() + INTERVAL 30 DAY + INTERVAL 11 HOUR, 'Seminar Hall B', 150, 'SEMINAR', 'PENDING_APPROVAL',
     2, NULL, NOW(6), NOW(6), NOW(6) - INTERVAL 3 DAY, NULL),
 (6, 'Photography Walk',
     'A sunrise walk around the campus. Bring your own camera or phone.',
     CURDATE() + INTERVAL 25 DAY + INTERVAL 6 HOUR, 'Main Gate', 25, 'OTHER', 'DRAFT',
     2, NULL, NOW(6), NOW(6), NULL, NULL);

INSERT INTO registrations (id, event_id, student_id, status, attended, attendance_marked_at,
                           registered_at, reviewed_at, reviewed_by_id, updated_at) VALUES
 (1, 1, 3, 'PENDING',  0, NULL,                       NOW(6) - INTERVAL 1 DAY, NULL,                      NULL, NOW(6)),
 (2, 1, 5, 'APPROVED', 0, NULL,                       NOW(6) - INTERVAL 1 DAY, NOW(6) - INTERVAL 12 HOUR, 1,    NOW(6)),
 (3, 3, 4, 'APPROVED', 0, NULL,                       NOW(6) - INTERVAL 1 DAY, NOW(6) - INTERVAL 12 HOUR, 1,    NOW(6)),
 (4, 3, 5, 'PENDING',  0, NULL,                       NOW(6) - INTERVAL 1 DAY, NULL,                      NULL, NOW(6)),
 (5, 4, 3, 'APPROVED', 1, NOW(6) - INTERVAL 6 DAY,    NOW(6) - INTERVAL 9 DAY, NOW(6) - INTERVAL 8 DAY,  1,    NOW(6)),
 (6, 4, 4, 'APPROVED', 0, NULL,                       NOW(6) - INTERVAL 9 DAY, NOW(6) - INTERVAL 8 DAY,  1,    NOW(6));
