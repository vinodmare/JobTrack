package com.jobtrack.matching.service;

import com.jobtrack.matching.dto.MatchBreakdown;
import java.util.List;

public record MatchScoring(int score, MatchBreakdown breakdown, List<String> matchedSkills,
                           List<String> missingSkills, String explanation) { }
