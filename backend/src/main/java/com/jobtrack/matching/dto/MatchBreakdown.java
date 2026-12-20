package com.jobtrack.matching.dto;

public record MatchBreakdown(int skills, int seniority, int location, int salary,
                             int skillsWeight, int seniorityWeight, int locationWeight, int salaryWeight) { }
