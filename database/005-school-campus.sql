USE [MyHug];


GO
SET
ANSI_NULLS ON;


SET
QUOTED_IDENTIFIER ON;


GO IF COL_LENGTH('dbo.KnowledgeArticles', 'SourceUrl') IS NULL
ALTER TABLE dbo.KnowledgeArticles
ADD SourceUrl NVARCHAR(300) NULL;


IF OBJECT_ID('dbo.CampusPlaces', 'U') IS NULL
CREATE TABLE dbo.CampusPlaces (
    PlaceId NVARCHAR(40) NOT NULL PRIMARY KEY,
    CampusId NVARCHAR(20) NOT NULL REFERENCES dbo.Campuses (CampusId),
    Name NVARCHAR(150) NOT NULL,
    Code NVARCHAR(20) NOT NULL,
    Kind NVARCHAR(30) NOT NULL,
    Description NVARCHAR(1800) NOT NULL,
    Hours NVARCHAR(150) NOT NULL,
    Directions NVARCHAR(1200) NOT NULL,
    X INT NOT NULL CHECK (X BETWEEN 0 AND 90),
    Y INT NOT NULL CHECK (Y BETWEEN 0 AND 90),
    Accessible BIT NOT NULL,
    CONSTRAINT UQ_CampusPlace UNIQUE (CampusId, Code)
);


IF OBJECT_ID('dbo.CampusRooms', 'U') IS NULL
CREATE TABLE dbo.CampusRooms (
    RoomId NVARCHAR(40) NOT NULL PRIMARY KEY,
    CampusId NVARCHAR(20) NOT NULL REFERENCES dbo.Campuses (CampusId),
    PlaceId NVARCHAR(40) NOT NULL REFERENCES dbo.CampusPlaces (PlaceId),
    Code NVARCHAR(30) NOT NULL,
    Floor INT NOT NULL CHECK (Floor BETWEEN 0 AND 20),
    Capacity INT NOT NULL CHECK (Capacity > 0),
    Equipment NVARCHAR(500) NOT NULL,
    CONSTRAINT UQ_CampusRoom UNIQUE (CampusId, Code)
);


IF OBJECT_ID('dbo.SchoolPublications', 'U') IS NULL
CREATE TABLE dbo.SchoolPublications (
    PublicationId BIGINT IDENTITY(1, 1) NOT NULL PRIMARY KEY,
    Kind NVARCHAR(20) NOT NULL CHECK (Kind IN ('NEWS', 'EVENT', 'RESOURCE', 'ROADMAP')),
    Slug NVARCHAR(100) NOT NULL UNIQUE,
    Title NVARCHAR(180) NOT NULL,
    Category NVARCHAR(80) NOT NULL,
    Summary NVARCHAR(500) NOT NULL,
    Body NVARCHAR(MAX) NOT NULL,
    Status NVARCHAR(20) NOT NULL CHECK (Status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CampusId NVARCHAR(20) NULL REFERENCES dbo.Campuses (CampusId),
    Owner NVARCHAR(120) NOT NULL,
    PublishedAt DATETIME2(0) NOT NULL,
    UpdatedAt DATETIME2(0) NOT NULL,
    StartsAt DATETIME2(0) NULL,
    EndsAt DATETIME2(0) NULL,
    Deadline DATETIME2(0) NULL,
    Capacity INT NULL CHECK (Capacity > 0),
    PlaceId NVARCHAR(40) NULL REFERENCES dbo.CampusPlaces (PlaceId),
    Format NVARCHAR(20) NULL,
    ExternalUrl NVARCHAR(300) NULL,
    CourseCode NVARCHAR(20) NULL REFERENCES dbo.AcademicCourses (CourseCode),
    Phase NVARCHAR(20) NULL CHECK (Phase IN ('PLANNED', 'IN_PROGRESS', 'DELIVERED')),
    Progress INT NULL CHECK (Progress BETWEEN 0 AND 100),
    CHECK (
        EndsAt IS NULL
        OR StartsAt IS NULL
        OR EndsAt > StartsAt
    )
);


IF OBJECT_ID('dbo.EventRegistrations', 'U') IS NULL
CREATE TABLE dbo.EventRegistrations (
    RegistrationId BIGINT IDENTITY(1, 1) NOT NULL PRIMARY KEY,
    EventId BIGINT NOT NULL REFERENCES dbo.SchoolPublications (PublicationId),
    AccountId BIGINT NOT NULL REFERENCES dbo.Accounts (AccountId),
    Status NVARCHAR(20) NOT NULL CHECK (Status IN ('REGISTERED', 'CANCELLED')),
    CreatedAt DATETIME2(0) NOT NULL,
    CONSTRAINT UQ_EventRegistration UNIQUE (EventId, AccountId)
);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = 'IX_Publication_KindStatus'
        AND object_id = OBJECT_ID('dbo.SchoolPublications')
)
CREATE INDEX IX_Publication_KindStatus ON dbo.SchoolPublications (Kind, Status, PublishedAt DESC);


GO
