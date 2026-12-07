# Sample API requests and responses

Log in once and reuse the cookie: `curl -c cookies.txt -H 'Content-Type: application/json' -d '{...}' http://localhost:8080/api/auth/login`,
then add `-b cookies.txt` to later calls.

## Login  `POST /api/auth/login`
```json
{ "email": "organizer@college.edu", "password": "Organizer@123" }
```
200:
```json
{ "id": 2, "fullName": "Dr. Meera Nair", "email": "organizer@college.edu", "role": "ORGANIZER",
  "enabled": true, "createdAt": "2026-12-05T10:00:00.123456" }
```

## Create event  `POST /api/events` (organizer)
```json
{ "title": "Robotics Workshop", "description": "Build a line-following robot.",
  "eventDateTime": "2026-12-28T10:00", "venue": "Lab 3", "capacity": 40, "category": "WORKSHOP" }
```
201:
```json
{ "id": 7, "title": "Robotics Workshop", "description": "Build a line-following robot.",
  "eventDateTime": "2026-12-28T10:00:00", "venue": "Lab 3", "capacity": 40, "seatsTaken": 0, "availableSeats": 40,
  "category": "WORKSHOP", "status": "DRAFT", "organizerId": 2, "organizerName": "Dr. Meera Nair",
  "rejectionReason": null, "createdAt": "2026-12-06T09:30:00.5", "updatedAt": "2026-12-06T09:30:00.5",
  "submittedAt": null, "reviewedAt": null, "cancelledAt": null }
```

## Submit and approve
`POST /api/events/7/submit` -> `"status": "PENDING_APPROVAL"` with `submittedAt` set.
`POST /api/admin/events/7/approve` -> `"status": "PUBLISHED"`, `reviewedAt` set.
Reject: `POST /api/admin/events/7/reject` body `{ "reason": "Venue is booked that day" }` -> `"status": "REJECTED"`.

## Search events  `GET /api/events?keyword=workshop&category=WORKSHOP&page=0&size=9`
```json
{ "content": [ { "id": 1, "title": "AI and Machine Learning Workshop", "capacity": 40, "seatsTaken": 2,
                 "availableSeats": 38, "category": "WORKSHOP", "status": "PUBLISHED" } ],
  "page": 0, "size": 9, "totalElements": 1, "totalPages": 1 }
```
(abridged: each item has all `EventResponse` fields)

## Register  `POST /api/events/1/registrations` (student)
201:
```json
{ "id": 7, "eventId": 1, "eventTitle": "AI and Machine Learning Workshop", "eventDateTime": "2026-12-16T10:00:00",
  "venue": "Seminar Hall A", "studentId": 4, "studentName": "Diya Patel", "studentEmail": "diya@college.edu",
  "status": "PENDING", "attended": false, "attendanceMarkedAt": null, "registeredAt": "2026-12-06T09:35:00.2",
  "reviewedAt": null, "reviewedByName": null, "remarks": null, "certificateAvailable": false }
```

## Approve registration  `POST /api/admin/registrations/7/approve`
Returns the same shape with `"status": "APPROVED"`, `"reviewedAt"` and `"reviewedByName": "Admin User"`.

## Mark attendance  `PATCH /api/registrations/6/attendance` (organizer)
```json
{ "attended": true }
```
200 -> `"attended": true`, `"attendanceMarkedAt": "..."`, `"certificateAvailable": true`.

## Certificate  `GET /api/registrations/5/certificate`
`200 OK`, `Content-Type: application/pdf`, `Content-Disposition: attachment; filename="certificate-5.pdf"`.

## Error responses (one shape everywhere)
Validation, 400:
```json
{ "timestamp": "2026-12-06T09:40:00Z", "status": 400, "error": "Bad Request", "message": "Validation failed",
  "path": "/api/events",
  "fieldErrors": { "title": "Title is required", "capacity": "Capacity must be at least 1",
                   "eventDateTime": "Date and time must be in the future" } }
```
Event full, 409:
```json
{ "timestamp": "2026-12-06T09:41:00Z", "status": 409, "error": "Conflict", "message": "The event is full",
  "path": "/api/events/3/registrations" }
```
Not logged in, 401:
```json
{ "timestamp": "2026-12-06T09:42:00Z", "status": 401, "error": "Unauthorized",
  "message": "Authentication required", "path": "/api/events" }
```
Wrong role, 403:
```json
{ "timestamp": "2026-12-06T09:43:00Z", "status": 403, "error": "Forbidden",
  "message": "You do not have permission to perform this action", "path": "/api/admin/events/7/approve" }
```
