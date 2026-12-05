-- Optional upgrade for an existing pre-MyHug demo database; existing audit/chat text is retained.
USE [MyHug];


GO
SET
XACT_ABORT ON;


BEGIN TRANSACTION;


UPDATE dbo.Accounts
SET
    Email = REPLACE(Email, N'@timeless.local', N'@myhug.example')
WHERE
    Email LIKE N'%@timeless.local';


UPDATE dbo.KnowledgeArticles
SET
    Body = REPLACE(Body, N'TimeLess', N'MyHug'),
    SourceLabel = REPLACE(SourceLabel, N'TimeLess', N'MyHug');


UPDATE dbo.StudentApplications
SET
    Reference = REPLACE(Reference, N'TL-DEMO-', N'MH-DEMO-'),
    Details = REPLACE(Details, N'TimeLess', N'MyHug'),
    ResultNote = REPLACE(ResultNote, N'TimeLess', N'MyHug');


UPDATE dbo.StudentAppointments
SET
    Note = REPLACE(Note, N'TimeLess', N'MyHug');


UPDATE dbo.Conversations
SET
    Title = REPLACE(
        REPLACE(Title, N'TimeLess', N'MyHug'),
        N'TL-',
        N'MH-'
    );


UPDATE dbo.Messages
SET
    Body = REPLACE(Body, N'TimeLess', N'MyHug')
WHERE
    Body LIKE N'%TimeLess%';


UPDATE dbo.QueueTickets
SET
    TicketNumber = REPLACE(TicketNumber, N'TL-', N'MH-')
WHERE
    TicketNumber LIKE N'TL-%';


UPDATE dbo.Notifications
SET
    Title = REPLACE(
        REPLACE(Title, N'TimeLess', N'MyHug'),
        N'TL-',
        N'MH-'
    ),
    Body = REPLACE(
        REPLACE(Body, N'TimeLess', N'MyHug'),
        N'TL-',
        N'MH-'
    );


UPDATE dbo.SupportCases
SET
    CaseNumber = REPLACE(CaseNumber, N'TL-', N'MH-')
WHERE
    CaseNumber LIKE N'TL-%';


COMMIT TRANSACTION;


GO
