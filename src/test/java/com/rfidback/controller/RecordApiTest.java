package com.rfidback.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rfidback.entity.ActivityEntity;
import com.rfidback.entity.ReaderEntity;
import com.rfidback.entity.RecordAnomaly;
import com.rfidback.entity.RecordConformityChangeEntity;
import com.rfidback.entity.RecordEntity;
import com.rfidback.entity.Role;
import com.rfidback.entity.TagEntity;
import com.rfidback.entity.PickerEntity;
import com.rfidback.entity.UserEntity;
import com.rfidback.repository.ActivityRepository;
import com.rfidback.repository.PickerRepository;
import com.rfidback.repository.ReaderRepository;
import com.rfidback.repository.RecordConformityChangeRepository;
import com.rfidback.repository.RecordRepository;
import com.rfidback.repository.TagRepository;
import com.rfidback.repository.UserRepository;
import com.rfidback.support.ReferenceTagUids;

/** HTTP-level checks of the /api/records routes (spec 005). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RecordApiTest {

    private static final String READER_NAME = "Reader record test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ReaderRepository readerRepository;

    @Autowired
    private RecordRepository recordRepository;

    @Autowired
    private RecordConformityChangeRepository recordConformityChangeRepository;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PickerRepository pickerRepository;

    private ReaderEntity reader;

    @BeforeEach
    void setUp() {
        reader = readerRepository.save(ReaderEntity.builder().name(READER_NAME).build());
        userRepository.save(appUser("record-admin", Role.ADMINISTRATEUR));
        userRepository.save(appUser("record-op", Role.OPERATEUR));
        userRepository.save(appUser("record-chef", Role.CHEF_EQUIPE));
    }

    // --- last 10 records of a reader (US1, SC-001) ---

    @Test
    void listLatest_returnsAtMostTenNewestFirst() throws Exception {
        List<String> uids = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            uids.add("LIST-" + i);
            saveRecord("LIST-" + i, true);
        }

        MvcResult result = mockMvc.perform(get("/api/records/readers/{readerId}", READER_NAME).with(asOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records.length()").value(10))
                .andReturn();

        JsonNode records = objectMapper.readTree(result.getResponse().getContentAsString()).get("records");
        OffsetDateTime previous = null;
        for (JsonNode record : records) {
            assertThat(uids).contains(record.get("tagUid").asText());
            OffsetDateTime creationDate = OffsetDateTime.parse(record.get("creationDate").asText());
            if (previous != null) {
                assertThat(creationDate).isBeforeOrEqualTo(previous);
            }
            previous = creationDate;
        }
    }

    @Test
    void scan_uidInTheFormTheReadersSend_isRecorded() throws Exception {
        String asReaderSends = ReferenceTagUids.nextInListAsReaderSends();

        scan(asReaderSends, true).andExpect(status().isOk());

        mockMvc.perform(get("/api/records/readers/{readerId}", READER_NAME).with(asOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records[?(@.tagUid == '%s')]".formatted(asReaderSends), hasSize(1)))
                .andExpect(jsonPath("$.records[0].tagOffList").doesNotExist());
    }

    @Test
    void listLatest_unknownReader_returns404() throws Exception {
        mockMvc.perform(get("/api/records/readers/unknown-reader").with(asOperator()))
                .andExpect(status().isNotFound());
    }

    // --- compliance change and its history (US2, FR-003, FR-006) ---

    @Test
    void patchConformity_differentValue_returns204_andRecordsChange() throws Exception {
        RecordEntity record = saveRecord("PATCH-1", true);

        patchConformity(record, false, asOperator()).andExpect(status().isNoContent());

        assertThat(recordRepository.findById(record.getId()).orElseThrow().isCompliant()).isFalse();
        List<RecordConformityChangeEntity> changes = changesOf(record);
        assertThat(changes).hasSize(1);
        assertThat(changes.get(0).isPreviousCompliant()).isTrue();
        assertThat(changes.get(0).isNewCompliant()).isFalse();
        assertThat(changes.get(0).getAuthor().getUsername()).isEqualTo("record-op");
    }

    @Test
    void patchConformity_asChefEquipe_returns204_andRecordsChange() throws Exception {
        RecordEntity record = saveRecord("PATCH-CHEF", true);

        patchConformity(record, false, asChefEquipe()).andExpect(status().isNoContent());

        assertThat(recordRepository.findById(record.getId()).orElseThrow().isCompliant()).isFalse();
        List<RecordConformityChangeEntity> changes = changesOf(record);
        assertThat(changes).hasSize(1);
        assertThat(changes.get(0).getAuthor().getUsername()).isEqualTo("record-chef");
    }

    @Test
    void patchConformity_sameValueTwice_recordsOneChange() throws Exception {
        RecordEntity record = saveRecord("PATCH-2", true);

        patchConformity(record, false, asOperator()).andExpect(status().isNoContent());
        patchConformity(record, false, asOperator()).andExpect(status().isNoContent());

        assertThat(changesOf(record)).hasSize(1);
    }

    @Test
    void patchConformity_backAndForth_recordsTwoChangesInOrder() throws Exception {
        RecordEntity record = saveRecord("PATCH-3", true);

        patchConformity(record, false, asOperator()).andExpect(status().isNoContent());
        patchConformity(record, true, asOperator()).andExpect(status().isNoContent());

        List<RecordConformityChangeEntity> changes = changesOf(record);
        assertThat(changes).hasSize(2);
        assertThat(changes.get(0).isPreviousCompliant()).isTrue();
        assertThat(changes.get(0).isNewCompliant()).isFalse();
        assertThat(changes.get(1).isPreviousCompliant()).isFalse();
        assertThat(changes.get(1).isNewCompliant()).isTrue();
    }

    @Test
    void patchConformity_unknownRecord_returns404() throws Exception {
        mockMvc.perform(patch("/api/records/{recordId}/conformity", UUID.randomUUID())
                .with(asOperator()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"isCompliant\":false}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void patchConformity_missingValue_returns400() throws Exception {
        RecordEntity record = saveRecord("PATCH-4", true);

        patchConformity(record, null, asOperator()).andExpect(status().isBadRequest());

        assertThat(changesOf(record)).isEmpty();
    }

    @Test
    void duplicateScanAfterChange_doesNotLowerRecord() throws Exception {
        String uid = ReferenceTagUids.nextInList();
        scan(uid, true).andExpect(status().isOk());
        RecordEntity record = latestRecord();
        patchConformity(record, false, asOperator()).andExpect(status().isNoContent());
        patchConformity(record, true, asOperator()).andExpect(status().isNoContent());

        scan(uid, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Duplicate read ignored"))
                .andExpect(jsonPath("$.isCompliant").value(true));

        assertThat(latestRecord().getId()).isEqualTo(record.getId());
        assertThat(recordRepository.findById(record.getId()).orElseThrow().isCompliant()).isTrue();
        assertThat(changesOf(record)).hasSize(2);
    }

    @Test
    void duplicateScanWithoutChange_stillLowersRecord() throws Exception {
        String uid = ReferenceTagUids.nextInList();
        scan(uid, true).andExpect(status().isOk());
        RecordEntity record = latestRecord();

        scan(uid, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isCompliant").value(false));

        assertThat(recordRepository.findById(record.getId()).orElseThrow().isCompliant()).isFalse();
        assertThat(changesOf(record)).isEmpty();
    }

    // --- compliance history (US3, FR-007) ---

    @Test
    void history_afterTwoChanges_returnsThemOldestFirst() throws Exception {
        RecordEntity record = saveRecord("HIST-1", true);
        patchConformity(record, false, asOperator()).andExpect(status().isNoContent());
        patchConformity(record, true, asOperator()).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/records/{recordId}/conformity-history", record.getId()).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changes.length()").value(2))
                .andExpect(jsonPath("$.changes[0].previousIsCompliant").value(true))
                .andExpect(jsonPath("$.changes[0].newIsCompliant").value(false))
                .andExpect(jsonPath("$.changes[0].authorUsername").value("record-op"))
                .andExpect(jsonPath("$.changes[0].authorType").value("USER"))
                .andExpect(content().string(not(containsString("authorReaderUid"))))
                .andExpect(jsonPath("$.changes[0].changedAt").isNotEmpty())
                .andExpect(jsonPath("$.changes[1].previousIsCompliant").value(false))
                .andExpect(jsonPath("$.changes[1].newIsCompliant").value(true));
    }

    @Test
    void history_neverChanged_returnsEmptyList() throws Exception {
        RecordEntity record = saveRecord("HIST-2", true);

        mockMvc.perform(get("/api/records/{recordId}/conformity-history", record.getId()).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changes.length()").value(0));
    }

    @Test
    void history_unknownRecord_returns404() throws Exception {
        mockMvc.perform(get("/api/records/{recordId}/conformity-history", UUID.randomUUID()).with(asAdmin()))
                .andExpect(status().isNotFound());
    }

    @Test
    void history_asChefEquipe_returns403() throws Exception {
        RecordEntity record = saveRecord("HIST-4", true);

        mockMvc.perform(get("/api/records/{recordId}/conformity-history", record.getId()).with(asChefEquipe()))
                .andExpect(status().isForbidden());
    }

    @Test
    void history_asOperator_returns403() throws Exception {
        RecordEntity record = saveRecord("HIST-3", true);

        mockMvc.perform(get("/api/records/{recordId}/conformity-history", record.getId()).with(asOperator()))
                .andExpect(status().isForbidden());
    }

    // --- statuses, lifting an anomaly and the anomalies list (spec 015, FR-009, FR-010, FR-015) ---

    @Test
    void listLatest_givesEachRecordsStatus() throws Exception {
        saveRecord("STATUS-OK", true);
        saveRecord("STATUS-KO", false);
        saveAnomaly("STATUS-DOUBLON", RecordAnomaly.DOUBLON_PERDU);
        saveAnomaly("STATUS-CHEAT", RecordAnomaly.CHEAT);

        mockMvc.perform(get("/api/records/readers/{readerId}", READER_NAME).with(asOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records[?(@.tagUid == 'STATUS-OK')].status").value(contains("CONFORME")))
                .andExpect(jsonPath("$.records[?(@.tagUid == 'STATUS-KO')].status").value(contains("NON_CONFORME")))
                .andExpect(jsonPath("$.records[?(@.tagUid == 'STATUS-DOUBLON')].status")
                        .value(contains("DOUBLON_PERDU")))
                .andExpect(jsonPath("$.records[?(@.tagUid == 'STATUS-DOUBLON')].isCompliant").value(contains(false)))
                .andExpect(jsonPath("$.records[?(@.tagUid == 'STATUS-CHEAT')].status").value(contains("CHEAT")));
    }

    @Test
    void patch_asAdmin_liftsACheat_andTheHistoryShowsIt() throws Exception {
        RecordEntity cheat = saveAnomaly("LIFT-CHEAT", RecordAnomaly.CHEAT);

        patchConformity(cheat, false, asAdmin()).andExpect(status().isNoContent());

        RecordEntity lifted = recordRepository.findById(cheat.getId()).orElseThrow();
        assertThat(lifted.getAnomaly()).isNull();
        assertThat(lifted.isCompliant()).isFalse();
        mockMvc.perform(get("/api/records/{recordId}/conformity-history", cheat.getId()).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changes", hasSize(1)))
                .andExpect(jsonPath("$.changes[0].previousStatus").value("CHEAT"))
                .andExpect(jsonPath("$.changes[0].newStatus").value("NON_CONFORME"))
                .andExpect(jsonPath("$.changes[0].authorUsername").value("record-admin"));

        // Once lifted, the record is ordinary again: an Opérateur may toggle it.
        patchConformity(cheat, true, asOperator()).andExpect(status().isNoContent());
        assertThat(recordRepository.findById(cheat.getId()).orElseThrow().isCompliant()).isTrue();
    }

    @Test
    void patch_asOperator_onADoublon_returns403AndChangesNothing() throws Exception {
        RecordEntity doublon = saveAnomaly("LIFT-DOUBLON", RecordAnomaly.DOUBLON_PERDU);

        patchConformity(doublon, true, asOperator()).andExpect(status().isForbidden());

        RecordEntity unchanged = recordRepository.findById(doublon.getId()).orElseThrow();
        assertThat(unchanged.getAnomaly()).isEqualTo(RecordAnomaly.DOUBLON_PERDU);
        assertThat(unchanged.isCompliant()).isFalse();
        assertThat(changesOf(doublon)).isEmpty();
    }

    @Test
    void patch_asChefEquipe_onACheat_returns403AndChangesNothing() throws Exception {
        RecordEntity cheat = saveAnomaly("LIFT-CHEAT-CHEF", RecordAnomaly.CHEAT);

        patchConformity(cheat, true, asChefEquipe()).andExpect(status().isForbidden());

        RecordEntity unchanged = recordRepository.findById(cheat.getId()).orElseThrow();
        assertThat(unchanged.getAnomaly()).isEqualTo(RecordAnomaly.CHEAT);
        assertThat(unchanged.isCompliant()).isFalse();
        assertThat(changesOf(cheat)).isEmpty();
    }

    @Test
    void anomalies_listsOnlyTheAnomaliesOfThePeriodAndReader_newestFirst() throws Exception {
        PickerEntity picker = pickerRepository.save(PickerEntity.builder().firstname("Ana").lastname("Lyse").build());
        saveRecord("ANOMALY-ORDINARY", false);
        RecordEntity doublon = saveAnomaly("ANOMALY-DOUBLON", RecordAnomaly.DOUBLON_PERDU);
        RecordEntity cheat = saveAnomaly("ANOMALY-CHEAT", RecordAnomaly.CHEAT);
        cheat.setPicker(picker);
        recordRepository.saveAndFlush(cheat);
        ReaderEntity other = readerRepository.save(ReaderEntity.builder().name("Other anomaly reader").build());
        TagEntity otherTag = tagRepository.save(TagEntity.builder().uid("ANOMALY-OTHER-LINE").build());
        recordRepository.saveAndFlush(RecordEntity.builder().tag(otherTag).reader(other).compliant(false)
                .anomaly(RecordAnomaly.CHEAT).build());

        mockMvc.perform(get("/api/records/anomalies").param("readerId", reader.getId().toString()).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].id").value(cheat.getId().toString()))
                .andExpect(jsonPath("$.content[0].status").value("CHEAT"))
                .andExpect(jsonPath("$.content[0].tagUid").value("ANOMALY-CHEAT"))
                .andExpect(jsonPath("$.content[0].readerUid").value(READER_NAME))
                .andExpect(jsonPath("$.content[0].pickerLastname").value("Lyse"))
                .andExpect(jsonPath("$.content[1].id").value(doublon.getId().toString()))
                .andExpect(jsonPath("$.content[1].status").value("DOUBLON_PERDU"))
                .andExpect(jsonPath("$.content[1].pickerId").value(nullValue()))
                .andExpect(jsonPath("$.metadata.totalElements").value(2));

        mockMvc.perform(get("/api/records/anomalies").param("readerId", reader.getId().toString())
                        .param("size", "1").with(asAdmin()))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.metadata.totalPages").value(2))
                .andExpect(jsonPath("$.metadata.hasNext").value(true));
    }

    @Test
    void anomalies_aLiftedRecordLeavesTheList() throws Exception {
        RecordEntity cheat = saveAnomaly("ANOMALY-LIFTED", RecordAnomaly.CHEAT);
        patchConformity(cheat, true, asAdmin()).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/records/anomalies").param("readerId", reader.getId().toString()).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.metadata.totalElements").value(0));
    }

    @Test
    void anomalies_moreThan31Days_returns400_andOperatorGets403() throws Exception {
        mockMvc.perform(get("/api/records/anomalies").param("period", "CUSTOM").param("from", "2026-01-01")
                        .param("to", "2026-03-01").with(asAdmin()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/records/anomalies").with(asOperator()))
                .andExpect(status().isForbidden());
    }

    private RecordEntity saveAnomaly(String tagUid, RecordAnomaly anomaly) {
        RecordEntity record = saveRecord(tagUid, false);
        record.setAnomaly(anomaly);
        return recordRepository.saveAndFlush(record);
    }

    private ResultActions patchConformity(RecordEntity record, Boolean isCompliant, RequestPostProcessor who)
            throws Exception {
        String body = isCompliant == null ? "{}" : objectMapper.writeValueAsString(Map.of("isCompliant", isCompliant));
        return mockMvc.perform(patch("/api/records/{recordId}/conformity", record.getId())
                .with(who).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions scan(String uid, boolean isCompliant) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("uid", uid);
        body.put("isCompliant", isCompliant);
        return mockMvc.perform(post("/api/tags/scan")
                .header("x-api-token", reader.getApitoken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private RecordEntity latestRecord() {
        return recordRepository.findTop10ByReader_NameOrderByCreationDateDesc(READER_NAME).get(0);
    }

    private List<RecordConformityChangeEntity> changesOf(RecordEntity record) {
        return recordConformityChangeRepository.findAllByRecordOrderByChangedAtAsc(record);
    }

    @Test
    void listLatest_showsEachRecordsActivity() throws Exception {
        ActivityEntity fraise = activityRepository.save(ActivityEntity.builder().name("Record fraise").build());
        saveRecord("ACTIVITY-NONE", true);
        RecordEntity withActivity = saveRecord("ACTIVITY-FRAISE", true);
        withActivity.setActivity(fraise);
        recordRepository.saveAndFlush(withActivity);

        mockMvc.perform(get("/api/records/readers/{readerId}", READER_NAME).with(asOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records[?(@.tagUid == 'ACTIVITY-FRAISE')].activityId")
                        .value(fraise.getId().toString()))
                .andExpect(jsonPath("$.records[?(@.tagUid == 'ACTIVITY-FRAISE')].activityName").value("Record fraise"))
                .andExpect(jsonPath("$.records[?(@.tagUid == 'ACTIVITY-NONE')].activityId").value(contains(nullValue())))
                .andExpect(jsonPath("$.records[?(@.tagUid == 'ACTIVITY-NONE')].activityName").value(contains(nullValue())));
    }

    private RecordEntity saveRecord(String tagUid, boolean compliant) {
        TagEntity tag = tagRepository.save(TagEntity.builder().uid(tagUid).build());
        return recordRepository.saveAndFlush(RecordEntity.builder().tag(tag).reader(reader).compliant(compliant).build());
    }

    private UserEntity appUser(String username, Role role) {
        return UserEntity.builder()
                .username(username)
                .passwordHash(passwordEncoder.encode("irrelevant"))
                .role(role)
                .enabled(true)
                .build();
    }

    // The usernames match saved users: a compliance change looks its author up by name.
    private static RequestPostProcessor asAdmin() {
        return user("record-admin").roles("ADMINISTRATEUR");
    }

    private static RequestPostProcessor asOperator() {
        return user("record-op").roles("OPERATEUR");
    }

    private static RequestPostProcessor asChefEquipe() {
        return user("record-chef").roles("CHEF_EQUIPE");
    }
}
