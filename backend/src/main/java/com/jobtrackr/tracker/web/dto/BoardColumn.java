package com.jobtrackr.tracker.web.dto;

import com.jobtrackr.tracker.domain.Stage;
import java.util.List;

public record BoardColumn(Stage stage, List<JobApplicationResponse> applications) {
}
