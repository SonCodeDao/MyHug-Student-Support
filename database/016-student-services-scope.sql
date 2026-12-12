USE [MyHug];
GO
SET XACT_ABORT ON;
BEGIN TRANSACTION;

UPDATE dbo.ProcedureDefinitions SET Department = N'Phòng công tác sinh viên';
UPDATE dbo.ProcedureDefinitions SET Active = 0
WHERE ProcedureId IN (N'bao-luu', N'gia-han', N'phuc-khao', N'xac-nhan-thu-phi', N'xac-nhan-du-thi');

UPDATE dbo.Services SET Department = N'Phòng công tác sinh viên';
UPDATE dbo.Services SET
    Name = N'Giấy tờ và xác nhận sinh viên', Category = N'Giấy tờ',
    Description = N'Hướng dẫn xin giấy tờ, cấp lại thẻ và xác nhận thông tin sinh viên.'
WHERE ServiceId = N'sv1';
UPDATE dbo.Services SET
    Name = N'Chính sách và hỗ trợ sinh viên', Category = N'Hỗ trợ sinh viên',
    Description = N'Tiếp nhận yêu cầu về chính sách hỗ trợ, học bổng và tài khoản sinh viên.'
WHERE ServiceId = N'sv2';
UPDATE dbo.Services SET
    Name = N'Tư vấn và tiếp nhận phản ánh', Category = N'Tư vấn',
    Description = N'Hướng dẫn chọn dịch vụ, đặt lịch tư vấn và gửi phản ánh.'
WHERE ServiceId = N'sv3';

UPDATE dbo.Accounts SET Department = N'Phòng công tác sinh viên'
WHERE Role IN (N'STAFF', N'DEPARTMENT_MANAGER');
UPDATE dbo.Accounts SET Active = 0
WHERE Username IN (N'demo.manager', N'demo.manager-finance', N'demo.manager-exams', N'demo.lecturer');

UPDATE dbo.AppointmentSlots SET Topic = N'Thủ tục và hỗ trợ sinh viên'
WHERE Topic = N'Lộ trình học tập và nghề nghiệp' AND StartsAt > SYSDATETIME();

UPDATE dbo.KnowledgeArticles
SET Body = REPLACE(REPLACE(REPLACE(Body, N'Phòng đào tạo', N'Phòng công tác sinh viên'),
    N'Phòng tài chính', N'Phòng công tác sinh viên'), N'Phòng khảo thí', N'Phòng công tác sinh viên')
WHERE Slug LIKE N'thu-tuc-%';
UPDATE dbo.KnowledgeArticles SET Status = N'ARCHIVED'
WHERE Slug IN (N'thu-tuc-bao-luu', N'thu-tuc-gia-han', N'thu-tuc-phuc-khao',
    N'thu-tuc-xac-nhan-thu-phi', N'thu-tuc-xac-nhan-du-thi');

COMMIT TRANSACTION;
GO
