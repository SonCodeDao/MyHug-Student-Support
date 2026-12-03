USE [MyHug];
GO

IF COL_LENGTH(N'dbo.Messages', N'ReadAt') IS NULL
    ALTER TABLE dbo.Messages ADD ReadAt DATETIME2(0) NULL;
GO

IF OBJECT_ID(N'dbo.StudentRestrictions', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.StudentRestrictions (
        RestrictionId BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_StudentRestrictions PRIMARY KEY,
        StudentAccountId BIGINT NOT NULL,
        CreatedByAccountId BIGINT NOT NULL,
        RevokedByAccountId BIGINT NULL,
        Reason NVARCHAR(500) NOT NULL,
        CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_StudentRestrictions_CreatedAt DEFAULT (SYSUTCDATETIME()),
        ExpiresAt DATETIME2(0) NOT NULL,
        RevokedAt DATETIME2(0) NULL,
        CONSTRAINT FK_StudentRestrictions_Student FOREIGN KEY (StudentAccountId) REFERENCES dbo.Accounts(AccountId),
        CONSTRAINT FK_StudentRestrictions_CreatedBy FOREIGN KEY (CreatedByAccountId) REFERENCES dbo.Accounts(AccountId),
        CONSTRAINT FK_StudentRestrictions_RevokedBy FOREIGN KEY (RevokedByAccountId) REFERENCES dbo.Accounts(AccountId),
        CONSTRAINT CK_StudentRestrictions_Reason CHECK (LEN(LTRIM(RTRIM(Reason))) >= 12)
    );
    CREATE INDEX IX_StudentRestrictions_Student_Expiry
        ON dbo.StudentRestrictions(StudentAccountId, ExpiresAt, RevokedAt);
END;
GO
