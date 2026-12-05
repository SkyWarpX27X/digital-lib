package ua.fictionallibrary.digital_lib.user.implementation;

import org.springframework.context.ApplicationEventPublisher;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import ua.fictionallibrary.digital_lib.common.PageRequests;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.fictionallibrary.digital_lib.audit.AuditAction;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;
import ua.fictionallibrary.digital_lib.starter.exception.DuplicateException;
import ua.fictionallibrary.digital_lib.user.*;
import ua.fictionallibrary.digital_lib.user.dto.LibraryCardOverviewResponse;
import ua.fictionallibrary.digital_lib.user.dto.LibraryCardRequest;
import ua.fictionallibrary.digital_lib.user.dto.LibraryCardResponse;

import java.util.UUID;

@Service
public class LibraryCardServiceImpl implements LibraryCardService {

    private final LibraryCardRepository libraryCardRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public LibraryCardServiceImpl(LibraryCardRepository repository, UserRepository userRepository, ApplicationEventPublisher eventPublisher) {
        this.libraryCardRepository = repository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    public LibraryCardResponse getLibraryCard(UUID userId) {
        return libraryCardRepository.findByOwnerId(userId)
                .map(this::toResponse)
                .orElseThrow(() -> new DataNotFoundException("Library card for user id " + userId + " doesn't exist"));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<LibraryCardOverviewResponse> getAllLibraryCards(@Nullable String q, Pageable pageable) {
        Pageable sorted = PageRequests.sorted(pageable, Sort.by("user.surname", "user.name"),
                Map.of("surname", "user.surname"), "ownerId");
        String query = (q == null || q.isBlank()) ? null : q.trim();
        return libraryCardRepository.searchWithOwner(query, sorted).map(card -> {
            User owner = card.getUser();
            return new LibraryCardOverviewResponse(card.getOwnerId(), owner.getSurname(), owner.getName(),
                    owner.getPatronymic(), card.getEmail(), card.getBirthYear(), card.getLivingAddress(),
                    card.getWorkOrStudyAddress());
        });
    }

    @Override
    @Transactional
    @AuditAction
    public LibraryCardResponse addLibraryCard(UUID userId, LibraryCardRequest card) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new DataNotFoundException(
                        "Invalid user " + userId + " doesn't exist"
                ));
        if (libraryCardRepository.existsByOwnerId(userId))
            throw new DuplicateException("Digital card for user " + userId + " already exists");

        LibraryCard saved = libraryCardRepository.save(toEntity(card, user));
        user.setLibraryCard(saved);
        eventPublisher.publishEvent(new LibraryCardAddedEvent(
                saved.toString()
        ));
        return toResponse(saved);
    }

    @Override
    @Transactional
    @AuditAction
    public LibraryCardResponse updateLibraryCard(UUID userId, LibraryCardRequest card) {
        LibraryCard existing = libraryCardRepository.findByOwnerId(userId)
                .orElseThrow(() -> new DataNotFoundException("Digital card for user " + userId + " doesn't exist"));
        existing.setEmail(card.email());
        existing.setPostCode(card.postcode());
        existing.setBirthYear(card.birthYear());
        existing.setLivingAddress(card.livingAddress());
        existing.setWorkOrStudyAddress(card.workOrStudyAddress());
        existing.setOrganisation(card.organisation());
        existing.setWorkPosition(card.workPosition());
        return toResponse(libraryCardRepository.save(existing));
    }

    @Override
    @Transactional(readOnly = true)
    public String getEmail(UUID userId) {
        return libraryCardRepository.findByOwnerId(userId)
                .map(LibraryCard::getEmail)
                .orElseThrow(() -> new DataNotFoundException("Library card for user id " + userId + " doesn't exist"));
    }

    @Override
    @Transactional
    @AuditAction
    public void deleteLibraryCard(UUID userId) {
        if (!libraryCardRepository.existsByOwnerId(userId))
            throw new DataNotFoundException("Can't delete non-existent library card for user " + userId);
        libraryCardRepository.deleteById(userId);
    }

    @Override
    public boolean exists(UUID userId) {
        return libraryCardRepository.existsByOwnerId(userId);
    }

    private LibraryCardResponse toResponse(LibraryCard entity) {
        return new LibraryCardResponse(entity.getOwnerId(), entity.getEmail(), entity.getPostCode(), entity.getBirthYear(),
                entity.getLivingAddress(), entity.getWorkOrStudyAddress(), entity.getOrganisation(), entity.getWorkPosition());
    }
    private LibraryCard toEntity(LibraryCardRequest request, User user) {
        LibraryCard card = new LibraryCard(user, request.email(), request.postcode(), request.birthYear(), request.livingAddress());
        card.setWorkOrStudyAddress(request.workOrStudyAddress());
        card.setOrganisation(request.organisation());
        card.setWorkPosition(request.workPosition());
        return card;
    }
}
