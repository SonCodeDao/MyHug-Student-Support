package edu.timeless.dto;

public record QueueBoardRow(int number, String fullName, short birthYear, String studentId,
        String counterName, String status, int estimatedWaitMinutes) { }
