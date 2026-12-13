USE [MyHug];
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'InformationRequestedAt') IS NULL
    ALTER TABLE dbo.StudentApplications ADD InformationRequestedAt DATETIME2 NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'CounterIntake') IS NULL
    ALTER TABLE dbo.StudentApplications ADD CounterIntake BIT NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'DecisionRequested') IS NULL
    ALTER TABLE dbo.StudentApplications ADD DecisionRequested BIT NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'DeliveredAt') IS NULL
    ALTER TABLE dbo.StudentApplications ADD DeliveredAt DATETIME2 NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'HandoffDueAt') IS NULL
    ALTER TABLE dbo.StudentApplications ADD HandoffDueAt DATETIME2 NULL;
GO
