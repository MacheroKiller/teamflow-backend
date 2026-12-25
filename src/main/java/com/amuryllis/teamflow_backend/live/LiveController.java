package com.amuryllis.teamflow_backend.live;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import com.amuryllis.teamflow_backend.change.ChangeRepository;
import com.amuryllis.teamflow_backend.project.ProjectService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Not in the docs: only the web can open it. */
@Hidden
@RestController
public class LiveController {

  private final LiveStreams streams;
  private final ProjectService projectService;
  private final ChangeRepository changeRepository;
  private final CurrentUser currentUser;

  public LiveController(
      LiveStreams streams,
      ProjectService projectService,
      ChangeRepository changeRepository,
      CurrentUser currentUser) {
    this.streams = streams;
    this.projectService = projectService;
    this.changeRepository = changeRepository;
    this.currentUser = currentUser;
  }

  @GetMapping("/api/v1/projects/{id}/events")
  public SseEmitter open(@PathVariable Long id, HttpServletResponse response) throws IOException {
    currentUser.requirePerson();
    projectService.get(id);

    SseEmitter emitter = streams.open(id, currentUser.username());
    // After it is open: a change in between arrives twice, never gets lost.
    emitter.send(LiveStreams.event(changeRepository.findLastId(id), Map.of()));

    response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, no-transform");
    // Tells nginx to pass each event at once instead of waiting to fill its buffer.
    response.setHeader("X-Accel-Buffering", "no");
    return emitter;
  }
}
