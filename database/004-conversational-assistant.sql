USE [MyHug];


GO IF OBJECT_ID('dbo.CK_Messages_Provider', 'C') IS NOT NULL
ALTER TABLE dbo.Messages DROP CONSTRAINT CK_Messages_Provider;


ALTER TABLE dbo.Messages
ADD CONSTRAINT CK_Messages_Provider CHECK (
    Provider IS NULL
    OR Provider IN (
        'GEMINI',
        'GEMINI_ACADEMIC',
        'SIMULATED',
        'ACADEMIC',
        'POLICY',
        'LOCAL'
    )
);


GO
