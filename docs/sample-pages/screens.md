# Sample screens (text renderings with representative data)

The real UI is responsive (cards/tables reflow on phones). Data below matches the demo seed.

## 1. Login  (`#/login`)
```
+----------------------------------------------------------+
| College Events                                 Login  Register
+----------------------------------------------------------+
|                 +------------------------+               |
|                 | Sign in                |               |
|                 | Email    [admin@college.edu     ]      |
|                 | Password [••••••••••            ]      |
|                 | [ Login ]                              |
|                 | New student? Create an account         |
|                 +------------------------+               |
+----------------------------------------------------------+
```

## 2. Event listing with search, filters and pagination  (`#/events`)
```
Events
Search [workshop        ] Category [All categories v] From [      ] To [      ] [x] Include past  [Filter]

+--------------------------+ +--------------------------+ +--------------------------+
| [Workshop]               | | [Cultural]               | | [Technical]              |
| AI and Machine Learning  | | Open Mic Night           | | Tech Fest Hackathon 2026 |
| Workshop                 | | 21 Dec 2026, 6:00 pm     | | 31 Dec 2026, 9:00 am     |
| 16 Dec 2026, 10:00 am    | | Open Air Theatre         | | Main Auditorium          |
| Seminar Hall A           | | 0 of 2 seats left [Details]| | 100 of 100 seats left    |
| 38 of 40 seats left      | +--------------------------+ +--------------------------+
+--------------------------+
                      [Previous]  Page 1 of 1 (3 total)  [Next]
```

## 3. Event detail and registration  (`#/events/1`, logged in as a student)
```
< All events
[Workshop] [Published]
AI and Machine Learning Workshop
When: 16 Dec 2026, 10:00 am   Where: Seminar Hall A
Organizer: Dr. Meera Nair     Seats: 2 taken, 38 left of 40
A hands-on introduction to machine learning with Python ...

[ Register ]            -> after click: "Your registration: [Pending]  [Cancel registration]"
```
Full event (Open Mic Night): the button is replaced by the badge **Event full**.

## 4. Administrator approval queues
Event approvals (`#/admin/events`, default filter = Pending approval):
```
Title                      Organizer       When                Status             Reviewed  Actions
Career Guidance Seminar    Dr. Meera Nair  05 Jan 2027 11:00   [Pending approval]  -        [Approve] [Reject]
```
Registration approvals (`#/admin/registrations`, default filter = Pending):
```
Student                         Event                       Registered         Status     Actions
Aarav Sharma                    AI and Machine Learning ... 05 Dec 2026 10:12  [Pending]  [Approve] [Reject]
aarav@college.edu               16 Dec 2026, 10:00 am
Rohan Iyer                      Open Mic Night              05 Dec 2026 10:12  [Pending]  [Approve] [Reject]
```
Reject opens a prompt for the reason, which is stored and shown to the organizer/student.

## 5. Organizer: registrations and attendance  (`#/events/4/registrations`)
```
< Python Bootcamp (completed)
Registrations     29 Nov 2026 10:00 am - Computer Lab 2 - 2/30 seats reserved
Student                  Status      Registered   Attended   Actions
Aarav Sharma             [Approved]  27 Nov       Yes        [Mark absent] [Certificate]
Diya Patel               [Approved]  27 Nov       No         [Mark present]
```

## 6. Student: my registrations and certificate  (`#/my-registrations`)
```
Event                      When               Status      Attended  Actions
Python Bootcamp (completed) 29 Nov 2026 10:00 [Approved]   Yes       [Download certificate]
AI and ML Workshop          16 Dec 2026 10:00 [Pending]    No        [Cancel]
```

## 7. Certificate (PDF, A4 landscape; `GET /api/registrations/5/certificate`)
```
+==================================================================+
| +--------------------------------------------------------------+ |
| |                CERTIFICATE OF PARTICIPATION                   | |
| |           This certificate is proudly presented to            | |
| |                       Aarav Sharma                            | |
| |               for successfully participating in               | |
| |                 Python Bootcamp (completed)                   | |
| |      held on 29 November 2026 at Computer Lab 2               | |
| |                Organized by Dr. Meera Nair                    | |
| |                                                               | |
| |            Certificate No: CEMS-0004-000005                   | |
| |       Issued by the College Event Management System           | |
| +--------------------------------------------------------------+ |
+==================================================================+
```
