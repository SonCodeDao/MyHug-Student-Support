USE [MyHug];
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'PendingAssigneeId') IS NULL
    ALTER TABLE dbo.StudentApplications ADD PendingAssigneeId BIGINT NULL;
GO
