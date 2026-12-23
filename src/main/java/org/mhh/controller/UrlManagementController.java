package org.mhh.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.mhh.domain.Url;
import org.mhh.dto.CreateUrlRequest;
import org.mhh.dto.UpdateUrlRequest;
import org.mhh.dto.UrlResponse;
import org.mhh.mapper.UrlMapper;
import org.mhh.service.UrlService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.mhh.exception.ErrorResponse;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "URL Management", description = "API for creating and managing short URLs")
public class UrlManagementController {

    private final org.mhh.service.ClickTelemetry telemetry;
    private final UrlService urlService;
    private final UrlMapper urlMapper;
    private final org.mhh.service.WorkspaceService workspaces;
    private final org.mhh.service.LinkAnalytics analytics;

    @GetMapping("/urls/{shortCode}/analytics")
    public ResponseEntity<java.util.List<org.mhh.service.LinkAnalytics.DailyClicks>> analytics(
            @PathVariable String shortCode, @RequestHeader(value = "X-Management-Token", required = false) String token) {
        Url link = urlService.findOwnedLink(shortCode, token);
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(analytics.recent(link.getId()));
    }

    @GetMapping("/urls/{shortCode}/analytics/report")
    @Operation(summary = "Get owner click totals and daily counts for an inclusive UTC date range")
    public org.mhh.service.LinkAnalytics.Report report(@PathVariable String shortCode,
            @RequestHeader(value = "X-Management-Token", required = false) String token,
            @RequestParam java.time.LocalDate from, @RequestParam java.time.LocalDate to) {
        return analytics.report(urlService.findOwnedLink(shortCode, token).getId(), from, to);
    }

    @Value("${app.base-url}")
    private String baseUrl;

    @PostMapping({"/urls", "/links"})
    @Operation(summary = "Create a short URL", description = "Creates a new short URL for the given original URL.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Short URL created successfully",
                    content = @Content(schema = @Schema(implementation = UrlResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid input data",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<UrlResponse> createShortUrl(
            @Parameter(description = "The original URL to be shortened", required = true)
            @Valid @RequestBody CreateUrlRequest request, java.security.Principal principal,
            @RequestHeader(value = "X-Workspace-Key", required = false) String workspaceKey) {

        UrlService.CreatedLink created = principal != null ? urlService.createPersonal(request)
                : workspaceKey == null ? urlService.createUrl(request) : workspaces.createLink(workspaceKey, request);
        var response = ResponseEntity.status(HttpStatus.CREATED).cacheControl(org.springframework.http.CacheControl.noStore());
        if (created.managementToken() != null) response.header("X-Management-Token", created.managementToken());
        return response.body(buildUrlResponse(created.url()));
    }

    @GetMapping("/urls/{shortCode}")
    @Operation(summary = "Get details for a short URL", description = "Retrieves details for a given short code.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Details found successfully",
                    content = @Content(schema = @Schema(implementation = UrlResponse.class))),
            @ApiResponse(responseCode = "404", description = "Short code not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<UrlResponse> getUrlDetails(
            @Parameter(description = "The short code to look up", required = true)
            @PathVariable String shortCode) {

        Url url = urlService.findByShortCode(shortCode);
        if (url.getOwnerId() != null) throw new org.mhh.auth.ApiFailure(404, "LINK_NOT_FOUND");
        UrlResponse details = buildUrlResponse(url);
        if (url.getWorkspaceId() != null) details.setClickCount(null);
        return ResponseEntity.ok(details);
    }

    @PostMapping("/urls/{shortCode}/management-token")
    public ResponseEntity<Void> rotateToken(@PathVariable String shortCode,
            @RequestHeader(value = "X-Management-Token", required = false) String token) {
        String replacement = urlService.rotateToken(shortCode, token);
        return ResponseEntity.noContent().header("X-Management-Token", replacement)
                .cacheControl(org.springframework.http.CacheControl.noStore()).build();
    }

    @PatchMapping("/urls/{shortCode}")
    @Operation(summary = "Update a short URL", description = "Changes the destination or expiration of a link. Requires the management token.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Short URL updated successfully",
                    content = @Content(schema = @Schema(implementation = UrlResponse.class))),
            @ApiResponse(responseCode = "403", description = "Missing or invalid management token"),
            @ApiResponse(responseCode = "404", description = "Short code not found"),
            @ApiResponse(responseCode = "409", description = "Destination already shortened")
    })
    public ResponseEntity<UrlResponse> updateShortUrl(
            @Parameter(description = "The short code to update", required = true)
            @PathVariable String shortCode,
            @RequestHeader(value = "X-Management-Token", required = false) String token,
            @Valid @RequestBody UpdateUrlRequest request) {

        Url url = urlService.updateByShortCode(shortCode, token, request);

        return ResponseEntity.ok(buildUrlResponse(url));
    }

    @DeleteMapping("/urls/{shortCode}")
    @Operation(summary = "Delete a short URL", description = "Deletes a URL entry by its short code.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Short URL deleted successfully"),
            @ApiResponse(responseCode = "404", description = "Short code not found")
    })
    public ResponseEntity<Void> deleteShortUrl(
            @Parameter(description = "The short code to delete", required = true)
            @PathVariable String shortCode,
            @RequestHeader(value = "X-Management-Token", required = false) String token) {

        urlService.deleteByShortCode(shortCode, token);

        return ResponseEntity.noContent().build();
    }


    @PatchMapping("/links/{code}")
    public UrlResponse edit(@PathVariable String code, @Valid @RequestBody org.mhh.dto.LinkPatch patch) {
        return buildUrlResponse(urlService.editPersonal(code, patch));
    }

    public record Verification(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=72) String password) {}
    public record Destination(String destination) {}

    @PostMapping("/links/{code}/verify")
    @Operation(summary = "Verify a password and consume one visit, returning the selected destination")
    public Destination verify(@PathVariable String code, @Valid @RequestBody Verification body,
                              jakarta.servlet.http.HttpServletRequest request,
                              @RequestHeader(value="User-Agent", required=false) String agent) {
        String target = urlService.resolve(code, agent, body.password(), true);
        telemetry.record(code, request.getRemoteAddr(), agent, request.getHeader("Referer"), java.time.Instant.now());
        return new Destination(target);
    }

    private UrlResponse buildUrlResponse(Url url) {
        UrlResponse response = urlMapper.urlToUrlResponse(url);
        response.setShortUrl(baseUrl + "/" + url.getShortCode());
        return response;
    }
}
