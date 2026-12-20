package com.jobtrack.jobs.source;

import java.util.List;

public interface JobSource {
    String key();
    String displayName();
    boolean enabled();
    List<DiscoveredJobDraft> fetch();
}
