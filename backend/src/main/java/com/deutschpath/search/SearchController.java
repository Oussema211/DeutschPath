package com.deutschpath.search;

import com.deutschpath.common.security.CurrentUser;
import com.deutschpath.search.SearchService.Results;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/student/search")
@Tag(name = "Search")
@SecurityRequirement(name = "bearer")
public class SearchController {
  static final int MAX_QUERY = 60;

  private final SearchService service;
  private final CurrentUser currentUser;

  public SearchController(SearchService service, CurrentUser currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  @GetMapping
  @Operation(summary = "Search my course: lessons and words (2 characters minimum, accents optional)")
  public Results search(@RequestParam String q) {
    return service.search(currentUser.id(), q.length() > MAX_QUERY ? q.substring(0, MAX_QUERY) : q);
  }
}
