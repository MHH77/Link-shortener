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
@RequestMapping("/api/v1/urls")
@RequiredArgsConstructor
@Tag(name = "URL Management", description = "API for creating and managing short URLs")
public class UrlManagementController {

    private final UrlService urlService;
    private final UrlMapper urlMapper;
    private final org.mhh.service.WorkspaceService workspaces;
    private final org.mhh.service.LinkAnalytics analytics;

    @GetMapping("/{shortCode}/analytics")
    public ResponseEntity<java.util.List<org.mhh.service.LinkAnalytics.DailyClicks>> analytics(
            @PathVariable String shortCode, @RequestHeader(value = "X-Management-Token", required = false) String token) {
        Url link = urlService.findOwnedLink(shortCode, token);
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(analytics.recent(link.getId()));
    }

    @GetMapping("/{shortCode}/analytics/report")
    @Operation(summary = "Get owner click totals and daily counts for an inclusive UTC date range")
    public org.mhh.service.LinkAnalytics.Report report(@PathVariable String shortCode,
            @RequestHeader(value = "X-Management-Token", required = false) String token,
            @RequestParam java.time.LocalDate from, @RequestParam java.time.LocalDate to) {
        return analytics.report(urlService.findOwnedLink(shortCode, token).getId(), from, to);
    }

    @Value("${app.base-url}")
    private String baseUrl;

    @PostMapping
    @Operation(summary = "Create a short URL", description = "Creates a new short URL for the given original URL.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Short URL created successfully",
                    content = @Content(schema = @Schema(implementation = UrlResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid input data",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<UrlResponse> createShortUrl(
            @Parameter(description = "The original URL to be shortened", required = true)
            @Valid @RequestBody CreateUrlRequest request,
            @RequestHeader(value = "X-Workspace-Key", required = false) String workspaceKey) {

        UrlService.CreatedLink created = workspaceKey == null ? urlService.createUrl(request)
                : workspaces.createLink(workspaceKey, request);

        return ResponseEntity.status(HttpStatus.CREATED)
                .header("X-Management-Token", created.managementToken())
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .body(buildUrlResponse(created.url()));
    }

    @GetMapping("/{shortCode}")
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
        UrlResponse details = buildUrlResponse(url);
        if (url.getWorkspaceId() != null) details.setClickCount(null);
        return ResponseEntity.ok(details);
    }

    @PostMapping("/{shortCode}/management-token")
    public ResponseEntity<Void> rotateToken(@PathVariable String shortCode,
            @RequestHeader(value = "X-Management-Token", required = false) String token) {
        String replacement = urlService.rotateToken(shortCode, token);
        return ResponseEntity.noContent().header("X-Management-Token", replacement)
                .cacheControl(org.springframework.http.CacheControl.noStore()).build();
    }

    @PatchMapping("/{shortCode}")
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

    @DeleteMapping("/{shortCode}")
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


    private UrlResponse buildUrlResponse(Url url) {
        UrlResponse response = urlMapper.urlToUrlResponse(url);
        response.setShortUrl(baseUrl + "/" + url.getShortCode());
        return response;
    }
}
