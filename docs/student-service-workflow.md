# MyHug student service workflow

## Online applications

1. A student saves a draft and submits it. The system validates the service fields and requires an attachment only when that procedure is configured to require one.
2. A staff member may accept an unassigned submission. A supervisor may assign or transfer it to an active staff member at the same campus; both parties and the student are notified, and the public timeline records who handed it over and why.
3. The assigned processor reviews the request. They can ask the student for missing information, or submit their recommendation for approval. Resubmission returns to the existing processor and restarts the expected turnaround window.
4. A supervisor or administrator reviews the recommendation and records the final decision. The processor cannot approve their own work. The decision, approver and time are retained on the application.
5. Students see the current processor, final approver, status, public updates, notifications and any issued result. Staff only notes remain hidden from students.

Status path: `DRAFT → SUBMITTED → REVIEWING → NEEDS_INFO → SUBMITTED` or `REVIEWING → APPROVAL_PENDING → APPROVED / REJECTED`.

## Online support requests

New requests start in the campus inbox. A staff member accepts an unassigned request by replying or moving it to processing. Supervisors can assign or transfer it to active staff at the same campus. Assignment, status changes and transfers are written into the conversation as system updates.

The processor replies to the student before marking the request resolved. A supervisor closes a resolved request. If a student gives a rating of one or two stars, the request reopens for follow-up and both the student and assigned staff are notified.

## Roles

- **Student:** submit and edit eligible applications, answer document requests, read public history, reply to support requests and rate resolved service.
- **Staff:** accept unassigned work, process applications assigned to them, request information, submit an approval recommendation and answer assigned support requests.
- **Supervisor:** assign or transfer within the campus, review applications submitted for approval, close resolved support requests and monitor the work history.
- **Administrator:** perform supervisor actions across campuses. Application assignment still targets staff at the application's campus.

## Database update

For an existing SQL Server database, run the idempotent migration before starting the updated application:

```powershell
sqlcmd -S localhost -E -C -f 65001 -b -i database\007-application-approval-workflow.sql
```

The migration adds application assignment/decision timestamps and permits the `APPROVAL_PENDING` status. Re-running `database\myhug.sql` also applies these schema updates.
