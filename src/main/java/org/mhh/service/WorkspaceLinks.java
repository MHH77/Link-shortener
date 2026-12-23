package org.mhh.service;

import lombok.RequiredArgsConstructor;
import org.mhh.auth.ApiFailure;
import org.mhh.domain.Url;
import org.mhh.dto.*;
import org.mhh.repository.UrlRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.List;

@Service
@Transactional
@PreAuthorize("hasAnyRole('USER','ADMIN')")
@RequiredArgsConstructor
public class WorkspaceLinks {
    private final OwnedWorkspaces owned;
    private final WorkspaceService membership;
    private final UrlRepository links;
    private final UrlService urls;
    private final LinkAnalytics analytics;

    public record Detail(String shortCode, String originalUrl, Instant expirationDate, long clickCount) {
        public static Detail of(Url link) {
            return new Detail(link.getShortCode(), link.getOriginalUrl(),
                    link.getExpirationDate()==null ? null : link.getExpirationDate().toInstant(), link.getClickCount());
        }
    }

    private Url require(long id, String code) {
        return links.findByWorkspaceIdAndShortCode(owned.require(id).getId(),code)
                .orElseThrow(() -> new ApiFailure(404,"LINK_NOT_FOUND"));
    }

    public List<UrlRepository.WorkspaceLink> list(long id, long beforeId) {
        return membership.list(owned.require(id),beforeId);
    }

    public UrlService.CreatedLink create(long id, CreateUrlRequest request) {
        var workspace = owned.require(id);
        var expiry = request.getExpirationDate();
        request.setExpirationDate(null);
        var created = membership.createLink(workspace,request);
        created.url().setExpirationDate(expiry);
        return created;
    }

    public Detail detail(long id, String code) { return Detail.of(require(id,code)); }

    public Detail update(long id, String code, UpdateUrlRequest request) {
        return Detail.of(urls.updateLocked(require(id,code),request));
    }

    public void delete(long id, String code) { urls.deleteLocked(require(id,code)); }

    public String rotate(long id, String code) { return urls.rotateLocked(require(id,code)); }

    public List<LinkAnalytics.DailyClicks> recent(long id, String code) {
        return analytics.recent(require(id,code).getId());
    }

    public LinkAnalytics.Report linkReport(long id, String code, LocalDate from, LocalDate to) {
        return analytics.report(require(id,code).getId(),from,to);
    }

    public LinkAnalytics.Report report(long id, LocalDate from, LocalDate to) {
        return analytics.workspaceReport(owned.require(id).getId(),from,to);
    }

    public List<LinkAnalytics.RankedLink> ranking(long id, LocalDate from, LocalDate to, int limit) {
        return analytics.topLinks(owned.require(id).getId(),from,to,limit);
    }
}
