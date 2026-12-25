package com.amuryllis.teamflow_backend.mcp;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Where a person sees what an assistant talks about. */
@Component
class WebLinks {

  private final String webUrl;

  WebLinks(@Value("${app.web-url}") String webUrl) {
    this.webUrl = webUrl;
  }

  String board() {
    return webUrl + "/";
  }

  String story(Long id) {
    return webUrl + "/stories/" + id;
  }
}
