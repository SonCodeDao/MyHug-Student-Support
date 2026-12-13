USE [MyHug];
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'RoutingDepartment') IS NULL
    ALTER TABLE dbo.StudentApplications ADD RoutingDepartment NVARCHAR(120) NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'PendingDepartment') IS NULL
    ALTER TABLE dbo.StudentApplications ADD PendingDepartment NVARCHAR(120) NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'ReviewerOverrideId') IS NULL
    ALTER TABLE dbo.StudentApplications ADD ReviewerOverrideId BIGINT NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'RecusedReviewerId') IS NULL
    ALTER TABLE dbo.StudentApplications ADD RecusedReviewerId BIGINT NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'CorrectionReason') IS NULL
    ALTER TABLE dbo.StudentApplications ADD CorrectionReason NVARCHAR(1000) NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'CorrectionVersion') IS NULL
    ALTER TABLE dbo.StudentApplications ADD CorrectionVersion INT NULL;
GO
