package com.amuryllis.teamflow_backend.live;

import com.amuryllis.teamflow_backend.account.SessionsClosed;
import com.amuryllis.teamflow_backend.change.StoryChanged;
import com.amuryllis.teamflow_backend.project.ProjectsChanged;
import com.amuryllis.teamflow_backend.ratelimit.TooManyRequestsException;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

/**
 * The open boards. An event only says which story changed and the id of the change: each board reads
 * its list again, with the same access rules as always. Whoever was away compares that id with the
 * one of its list, so nothing has to be kept for them.
 */
@Component
public class LiveStreams {

  private static final Logger log = LoggerFactory.getLogger(LiveStreams.class);
  private static final int MAX_PER_USER = 50;

  private record Stream(Long projectId, String username, SseEmitter emitter) {}

  private record Data(Long storyId) {}

  /** Tells a board to check everything, as when it connects. */
  static final Object ANYTHING = Map.of();

  /** Older than any change, so it says nothing about the stories. */
  private static final long NO_CHANGE = 0;

  private final Set<Stream> streams = ConcurrentHashMap.newKeySet();
  private final WorkspaceMemberRepository memberRepository;
  private final long lifetime;
  // Apart from the requests: a slow reader must not delay whoever changes a story.
  private final ScheduledExecutorService sender =
      Executors.newSingleThreadScheduledExecutor(
          Thread.ofPlatform().name("live-streams").daemon().factory());

  public LiveStreams(
      WorkspaceMemberRepository memberRepository,
      @Value("${app.live.heartbeat-seconds}") long heartbeat,
      @Value("${app.live.lifetime-minutes}") long lifetime) {
    this.memberRepository = memberRepository;
    this.lifetime = TimeUnit.MINUTES.toMillis(lifetime);
    // The proxies close what stays silent, and this is how a reader that left is noticed.
    sender.scheduleAtFixedRate(
        () -> send(stream -> true, () -> SseEmitter.event().comment("")),
        heartbeat,
        heartbeat,
        TimeUnit.SECONDS);
  }

  /** It ends by itself after a while: opening it again checks the session and the access again. */
  SseEmitter open(Long projectId, String username) {
    if (streams.stream().filter(s -> s.username().equals(username)).count() >= MAX_PER_USER) {
      throw new TooManyRequestsException("Too many boards open. Close one first.", 60);
    }
    var emitter = new SseEmitter(lifetime);
    var stream = new Stream(projectId, username, emitter);
    emitter.onCompletion(() -> streams.remove(stream));
    emitter.onError(error -> streams.remove(stream));
    emitter.onTimeout(emitter::complete);
    streams.add(stream);
    return emitter;
  }

  @TransactionalEventListener
  void onChange(StoryChanged change) {
    sender.execute(
        () -> {
          Predicate<Stream> isOfProject = s -> s.projectId().equals(change.projectId());
          if (streams.stream().noneMatch(isOfProject)) return;
          Set<String> members = memberRepository.findUsernamesOfProject(change.projectId());
          send(
              isOfProject.and(stream -> members.contains(stream.username())),
              () ->
                  event(
                      change.changeId(),
                      change.storyId() == null ? ANYTHING : new Data(change.storyId())));
        });
  }

  /** Also to who has another project open: the list of projects is the same for all of them. */
  @TransactionalEventListener
  void onProjects(ProjectsChanged change) {
    sender.execute(
        () -> {
          if (streams.isEmpty()) return;
          Set<String> members = memberRepository.findUsernames(change.workspaceId());
          send(
              stream ->
                  members.contains(stream.username()) || stream.username().equals(change.gone()),
              () -> event(NO_CHANGE, ANYTHING));
        });
  }

  /**
   * The boards of the closed sessions connect again, and find out. It waits a little: the window
   * where the password was changed is one of them, and it needs its new token first.
   */
  @TransactionalEventListener
  void onSessionsClosed(SessionsClosed closed) {
    List<Stream> open =
        streams.stream().filter(s -> s.username().equals(closed.username())).toList();
    sender.schedule(
        () -> open.forEach(stream -> stream.emitter().complete()), 5, TimeUnit.SECONDS);
  }

  /** Before the server stops, which waits for the open requests. */
  @EventListener(ContextClosedEvent.class)
  void close() {
    sender.shutdownNow();
    streams.forEach(stream -> stream.emitter().complete());
  }

  static SseEventBuilder event(Long changeId, Object data) {
    return SseEmitter.event().id(changeId.toString()).data(data);
  }

  private void send(Predicate<Stream> filter, Supplier<SseEventBuilder> event) {
    streams.stream()
        .filter(filter)
        .forEach(
            stream -> {
              try {
                stream.emitter().send(event.get());
              } catch (IOException | IllegalStateException e) {
                // It left. The container closes the request on its own.
                streams.remove(stream);
              } catch (RuntimeException e) {
                // An exception would stop the heartbeat for everybody.
                log.warn("Could not write to an open board", e);
              }
            });
  }
}
