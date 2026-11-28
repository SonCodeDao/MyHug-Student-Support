# MyHug student service workflow

## Online applications

1. A student saves a draft and submits it. The system validates the service fields and requires an attachment only when that procedure is configured to require one.
2. A staff member may accept an unassigned submission. A supervisor may assign or transfer it to an active staff member at the same campus; both parties and the student are notified, and the public timeline records who handed it over and why.
3. The assigned processor reviews the request. They can ask the student for missing information, or submit their recommendation for approval. Resubmission returns to the existing processor and restarts the expected turnaround window.
4. A supervisor or administrator reviews the recommendation and records the final decision. The processor cannot approve their own work. The decision, approver and time are retained on the application.
5. Students see the current processor, final approver, status, public updates, notifications and any issued result. Staff only notes remain hidden from students.

Status path: `DRAFT → SUBMITTED → REVIEWING → NEEDS_INFO → SUBMITTED` or `REVIEWING → APPROVAL_PENDING → APPROVED / REJECTED`.

## Online support requests

New requests start in the campus inbox with an expected first-response deadline. A staff member accepts an unassigned request by replying or moving it to processing. Supervisors can assign or transfer it to active staff at the same campus. Transfers require a reason and notify the student, previous owner and new owner.

The processor replies in the 1:1 chat, can ask the student for more information, and submits a proposed outcome when processing is complete. The request then enters manager review. A department manager can review cases only for their department and campus, approve the outcome, or return it to the processor with a required reason. An approved outcome appears to the student for review and rating; a supervisor or administrator can close the record. The student can reopen follow-up with a one- or two-star rating.

Each meaningful action is kept as a structured timeline event alongside the conversation: intake, assignment, transfer, student and staff replies, status changes, and manager decisions. The student dashboard shows active requests, the current owner, the next step, and the expected deadline. SLA time pauses while a reply is required from the student and resumes when the student responds.

Status path: `OPEN → IN_PROGRESS ↔ WAITING_STUDENT → APPROVAL_PENDING → RESOLVED → CLOSED`. A low student rating reopens a resolved or closed request as `IN_PROGRESS`.

## Roles

- **Student:** submit and edit eligible applications, answer document requests, read public history, reply to support requests and rate resolved service.
- **Staff:** accept unassigned work, process applications assigned to them, request information, submit an outcome for review and answer assigned support requests.
- **Department manager:** review support outcomes only for the manager's department and campus; approve or return with a reason. The manager cannot approve a case they processed themselves.
- **Supervisor:** assign or transfer within the campus, review application recommendations, review support outcomes, close approved support requests and monitor the work history.
- **Administrator:** perform supervisor actions across campuses. Application assignment still targets staff at the application's campus.

## Database update

For an existing SQL Server database, run the idempotent migration before starting the updated application:

```powershell
sqlcmd -S localhost -E -C -f 65001 -b -i database\011-student-day-and-support-review.sql
```

The migration adds department ownership to services, the support activity timeline, and the `APPROVAL_PENDING` workflow stage. It also backfills basic history for existing demo requests and adds a fictional finance request waiting for manager review. Apply `database\myhug.sql` first on a new database, then run the numbered migrations in order.
