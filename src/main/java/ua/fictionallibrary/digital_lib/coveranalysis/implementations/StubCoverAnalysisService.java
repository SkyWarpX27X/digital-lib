package ua.fictionallibrary.digital_lib.coveranalysis.implementations;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ua.fictionallibrary.digital_lib.coveranalysis.AnalysisStatus;
import ua.fictionallibrary.digital_lib.coveranalysis.CoverAnalysisService;
import ua.fictionallibrary.digital_lib.coveranalysis.dto.BookMetadataSuggestion;
import ua.fictionallibrary.digital_lib.coveranalysis.dto.CoverAnalysisResponse;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

//TODO remove after making real service
@Service
public class StubCoverAnalysisService implements CoverAnalysisService {
    private static final String STUB_USER = "Тестовий користувач";
    private static final BookMetadataSuggestion SUGGESTION = new BookMetadataSuggestion(
            "Тигролови", List.of("Іван Багряний"), "Історичний пригодницький роман", 1944,
            "Українська", "Книга", 0.9, "Заглушка: справжнє розпізнавання з'явиться після частини A");

    private final List<CoverAnalysisResponse> history = new CopyOnWriteArrayList<>(List.of(
            entry("tigrolovy.jpg", "image/jpeg", AnalysisStatus.SUCCESS, SUGGESTION, Duration.ofHours(3), null),
            entry("blurry-fail.png", "image/png", AnalysisStatus.FALLBACK, BookMetadataSuggestion.empty(), Duration.ofHours(2), null),
            entry("kobzar.webp", "image/webp", AnalysisStatus.SUCCESS, new BookMetadataSuggestion(
                    "Кобзар", List.of("Тарас Шевченко"), null, null, "Українська", "Стародрук", 0.55,
                    "Рік на обкладинці не видно"), Duration.ofHours(1), null)));

    @Override
    public CoverAnalysisResponse analyze(MultipartFile file, UUID userId) {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        boolean fail = name.contains("fail");
        CoverAnalysisResponse response = entry(name, file.getContentType(),
                fail ? AnalysisStatus.FALLBACK : AnalysisStatus.SUCCESS,
                fail ? BookMetadataSuggestion.empty() : SUGGESTION, Duration.ZERO, userId);
        history.add(response);
        return response;
    }

    @Override
    public Page<CoverAnalysisResponse> findHistory(@Nullable AnalysisStatus status, Pageable pageable) {
        List<CoverAnalysisResponse> matching = history.stream()
                .filter(a -> status == null || a.status() == status)
                .sorted(Comparator.comparing(CoverAnalysisResponse::createdAt).reversed())
                .toList();
        int from = (int) Math.min(pageable.getOffset(), matching.size());
        int to = Math.min(from + pageable.getPageSize(), matching.size());
        return new PageImpl<>(matching.subList(from, to), pageable, matching.size());
    }

    private static CoverAnalysisResponse entry(String fileName, String contentType, AnalysisStatus status,
                                               BookMetadataSuggestion suggestion, Duration age, @Nullable UUID userId) {
        return new CoverAnalysisResponse(UUID.randomUUID(), fileName, contentType, status, suggestion, 850,
                Instant.now().minus(age), userId == null ? UUID.randomUUID() : userId, STUB_USER);
    }
}
