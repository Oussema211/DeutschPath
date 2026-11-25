package com.deutschpath.ai;

import com.deutschpath.common.config.AiProperties;

/** Billable AI features, each with its own daily request quota per student. */
public enum AiFeature {
  WRITING,
  SPEAKING,
  GRADING,
  PRACTICE,
  PLACEMENT;

  public int dailyLimit(AiProperties.Limits l) {
    return switch (this) {
      case WRITING -> l.writingPerDay();
      case SPEAKING -> l.speakingPerDay();
      case GRADING -> l.gradingPerDay();
      case PRACTICE -> l.practicePerDay();
      case PLACEMENT -> l.placementPerDay();
    };
  }
}
