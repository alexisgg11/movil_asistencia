package com.example.asistenciaqr.service;

import com.example.asistenciaqr.document.WorkerCardPdf;
import com.example.asistenciaqr.error.RuleViolation;
import com.example.asistenciaqr.model.labor.CredentialModels.Card;
import com.example.asistenciaqr.model.labor.PeopleModels.CatalogItem;
import com.example.asistenciaqr.model.labor.PeopleModels.District;
import com.example.asistenciaqr.model.labor.PeopleModels.Draft;
import com.example.asistenciaqr.model.labor.PeopleModels.PhonePrefix;
import com.example.asistenciaqr.model.labor.PeopleModels.Worker;
import com.example.asistenciaqr.model.labor.PeopleModels.WorkerPage;
import com.example.asistenciaqr.repository.jdbc.JdbcCredentials;
import com.example.asistenciaqr.repository.jdbc.JdbcWorkers;
import com.example.asistenciaqr.storage.ProfilePhotos;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.example.asistenciaqr.error.RuleViolation.Kind.*;

@Service
public class LaborPeople {
    private static final Pattern NAME = Pattern.compile("\\p{L}[\\p{L}\\p{M} .'’\\-]*");
    private final JdbcWorkers workers;
    private final JdbcCredentials credentials;
    private final LaborAccess access;
    private final ProfilePhotos photos;
    private final WorkerCardPdf pdf;
    private final Clock clock;

    public LaborPeople(JdbcWorkers workers, JdbcCredentials credentials, LaborAccess access,
                       ProfilePhotos photos, WorkerCardPdf pdf, Clock clock) {
        this.workers = workers;
        this.credentials = credentials;
        this.access = access;
        this.photos = photos;
        this.pdf = pdf;
        this.clock = clock;
    }

    public Worker worker(String dni) {
        return workers.find(dni).orElseThrow(() -> new RuleViolation(NOT_FOUND, "PERSONA_NO_ENCONTRADA",
                "No se encontró la ficha del trabajador."));
    }

    public WorkerPage page(String text, int page, int size) {
        return workers.page(text.strip(), page, size);
    }

    @Transactional
    public Worker save(Draft draft, boolean newWorker) {
        Worker previous = null;
        if (!newWorker) {
            workers.lock(draft.dni());
            previous = worker(draft.dni());
        }
        validateContact(draft, previous);
        if (draft.fullName().length() > 120) throw invalid("El nombre completo supera 120 caracteres.");
        if (draft.cargoId() != null && (draft.areaId() == null ||
                workers.jobs(draft.areaId()).stream().noneMatch(job -> job.id() == draft.cargoId()))) {
            throw invalid("El cargo debe pertenecer al área seleccionada.");
        }
        Draft resolved = resolveDistrict(draft, previous);
        try {
            if (newWorker) {
                workers.create(resolved);
            } else {
                workers.update(resolved);
                if (!Objects.equals(previous.correo(), draft.correo())) {
                    credentials.revokeInvitations(draft.dni(), clock.instant());
                }
            }
        } catch (DataIntegrityViolationException ex) {
            throw new RuleViolation(CONFLICT, "FICHA_DUPLICADA", "Revisa si el DNI ya está registrado.");
        }
        return worker(draft.dni());
    }

    private void validateContact(Draft draft, Worker previous) {
        if (previous == null || !Objects.equals(previous.nombres(), draft.nombres()) ||
                !Objects.equals(previous.apellidos(), draft.apellidos())) {
            if (!NAME.matcher(draft.nombres()).matches() || !NAME.matcher(draft.apellidos()).matches()) {
                throw invalid("Escribe nombres y apellidos sin números ni símbolos.");
            }
        }
        if (previous != null && Objects.equals(previous.telefono(), draft.telefono()) &&
                Objects.equals(previous.prefijo(), draft.prefijo())) return;
        String phone = draft.telefono();
        if (phone == null) return;
        PhonePrefix rule = workers.phonePrefix(draft.prefijo())
                .orElseThrow(() -> invalid("Selecciona el código de país del teléfono."));
        if (!rule.accepts(phone)) {
            throw invalid(Objects.requireNonNullElse(rule.ayuda(), "Revisa la longitud del teléfono y su código de país."));
        }
    }

    private Draft resolveDistrict(Draft draft, Worker previous) {
        if (draft.distritoId() != null) {
            String name = workers.districtName(draft.distritoId())
                    .orElseThrow(() -> invalid("Selecciona un distrito del catálogo."));
            return draft.withDistrict(draft.distritoId(), name);
        }
        if (previous != null && Objects.equals(previous.distrito(), draft.distrito())) {
            return draft.withDistrict(previous.distritoId(), previous.distrito());
        }
        return draft;
    }

    @Transactional
    public Worker setActive(String dni, boolean active) {
        workers.lock(dni);
        worker(dni);
        workers.setActive(dni, active);
        if (!active) {
            access.revokeSessions(dni);
            credentials.revokeInvitations(dni, clock.instant());
            credentials.revokeCard(dni, clock.instant());
        }
        return worker(dni);
    }

    @Transactional
    public Worker grantReader(String dni, boolean permitted) {
        workers.lock(dni);
        worker(dni);
        workers.grantReader(dni, permitted);
        return worker(dni);
    }

    @Transactional
    public Worker upload(String dni, byte[] bytes, boolean official) {
        workers.lock(dni);
        worker(dni);
        UUID photo = UUID.randomUUID();
        byte[] jpeg = photos.normalize(bytes);
        workers.savePhoto(dni, photo, clock.instant(), official, jpeg);
        Worker updated = worker(dni);
        refreshActiveCardPhoto(updated);
        return updated;
    }

    @Transactional
    public Worker approveProfilePhoto(String dni, UUID photo) {
        workers.lock(dni);
        Worker current = worker(dni);
        if (!Objects.equals(photo, current.foto())) {
            throw new RuleViolation(CONFLICT, "FOTO_DESACTUALIZADA",
                    "La ficha tiene una foto nueva. Vuelve a abrirla para revisarla.");
        }
        workers.approvePhoto(dni, photo);
        Worker updated = worker(dni);
        refreshActiveCardPhoto(updated);
        return updated;
    }

    private void refreshActiveCardPhoto(Worker worker) {
        credentials.activeCard(worker.dni()).ifPresent(card -> refreshCardPhoto(card, worker));
    }

    public byte[] photo(String dni, UUID id) {
        if (!workers.ownsPhoto(dni, id)) {
            throw new RuleViolation(NOT_FOUND, "FOTO_NO_ENCONTRADA", "La foto no está disponible.");
        }
        return workers.photoBytes(id).orElseGet(() -> photos.readLegacy(id));
    }

    @Transactional
    public Card issueCard(String dni, boolean replace) {
        workers.lock(dni);
        Worker worker = worker(dni);
        if (!worker.activa()) throw invalid("Activa la ficha antes de emitir el carné.");
        var current = credentials.activeCard(dni);
        if (current.isPresent() && !replace) return refreshCardPhoto(current.get(), worker);
        if (worker.fotoOficial() == null) throw invalid("Carga una foto oficial antes de emitir el carné.");
        if (worker.area() == null || worker.cargo() == null) throw invalid("Selecciona el área y cargo del trabajador.");
        var format = credentials.format();
        String token = OpaqueTokens.create();
        UUID photoId = cardPhoto(worker);
        byte[] bytes = pdf.render(format, worker, photo(dni, photoId), LaborAccess.CARNE + token);
        Instant now = clock.instant();
        Card card = new Card(UUID.randomUUID(), dni, worker.fotoOficial(), photoId, bytes, null);
        credentials.revokeCard(dni, now);
        credentials.saveCard(card, format.id(), OpaqueTokens.digest(token), now);
        return card;
    }

    @Transactional
    public void revokeCard(String dni) {
        workers.lock(dni);
        worker(dni);
        credentials.revokeCard(dni, clock.instant());
    }

    @Transactional
    public Card card(String dni) {
        workers.lock(dni);
        var current = credentials.activeCard(dni).orElseThrow(() ->
                new RuleViolation(NOT_FOUND, "CARNE_NO_ENCONTRADO", "Emite el carné para descargarlo."));
        return refreshCardPhoto(current, worker(dni));
    }

    private Card refreshCardPhoto(Card current, Worker worker) {
        UUID latestPhoto = cardPhoto(worker);
        UUID officialPhoto = Objects.requireNonNullElse(worker.fotoOficial(), current.foto());
        boolean refreshPdf = latestPhoto != null && !latestPhoto.equals(current.fotoPdf());
        if (!refreshPdf && officialPhoto.equals(current.foto())) return current;

        byte[] bytes = refreshPdf ? pdf.replacePhoto(current.pdf(), photo(worker.dni(), latestPhoto)) : current.pdf();
        Card updated = new Card(current.id(), current.dni(), officialPhoto,
                refreshPdf ? latestPhoto : current.fotoPdf(), bytes, current.revocadoEn());
        credentials.updateCardPhoto(updated);
        return updated;
    }

    private static UUID cardPhoto(Worker worker) {
        return worker.foto() == null ? worker.fotoOficial() : worker.foto();
    }

    public List<CatalogItem> areas() { return workers.areas(); }
    public List<PhonePrefix> phonePrefixes() { return workers.phonePrefixes(); }
    public List<District> districts(String search) { return workers.districts(search); }
    public List<CatalogItem> jobs(long area) { return workers.jobs(area); }
    public CatalogItem addArea(String name) { return addCatalog(name, null); }
    public CatalogItem addJob(long area, String name) { return addCatalog(name, area); }

    private CatalogItem addCatalog(String name, Long area) {
        try {
            return area == null ? workers.addArea(name.strip()) : workers.addJob(area, name.strip());
        } catch (DataIntegrityViolationException ex) {
            throw new RuleViolation(CONFLICT, "CATALOGO_INVALIDO", "Revisa que el área exista y que el nombre sea único.");
        }
    }

    private static RuleViolation invalid(String message) {
        return new RuleViolation(INVALID, "FICHA_INVALIDA", message);
    }
}
