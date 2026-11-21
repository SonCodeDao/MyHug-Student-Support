-- Preserve exact map destinations when reopening a saved assistant conversation.
IF COL_LENGTH('dbo.Messages', 'SourceLinks') IS NULL
    ALTER TABLE dbo.Messages ADD SourceLinks NVARCHAR(MAX) NULL;
