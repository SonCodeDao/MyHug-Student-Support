-- Message files are private to the conversation and removed with that conversation.
IF OBJECT_ID(N'dbo.MessageAttachments', N'U') IS NULL BEGIN
CREATE TABLE dbo.MessageAttachments (
    AttachmentId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_MessageAttachments PRIMARY KEY,
    MessageId BIGINT NOT NULL,
    FileName NVARCHAR(180) NOT NULL,
    ContentType NVARCHAR(100) NOT NULL,
    SizeBytes BIGINT NOT NULL,
    Content VARBINARY(MAX) NOT NULL,
    UploadedAt DATETIME2(0) NOT NULL CONSTRAINT DF_MessageAttachments_UploadedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT FK_MessageAttachments_Message FOREIGN KEY (MessageId) REFERENCES dbo.Messages (MessageId) ON DELETE CASCADE,
    CONSTRAINT CK_MessageAttachments_Size CHECK (SizeBytes BETWEEN 1 AND 4194304),
    CONSTRAINT CK_MessageAttachments_Type CHECK (
        ContentType IN (
            N'application/pdf',
            N'image/png',
            N'image/jpeg',
            N'text/plain'
        )
    )
);


END;


GO
