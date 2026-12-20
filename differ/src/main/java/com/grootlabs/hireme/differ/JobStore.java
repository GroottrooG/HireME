package com.grootlabs.hireme.differ;

import jakarta.annotation.PostConstruct;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.BulkOperations.BulkMode;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/** Remembers every job we have seen, in the MongoDB collection {@code jobs}. */
@Component
@RequiredArgsConstructor
class JobStore {

    private final MongoTemplate mongo;

    /** Every poll looks up its board's jobs, and that must not read the whole collection. */
    @PostConstruct
    void createIndex() {
        mongo.indexOps(Job.class).createIndex(new Index("boardId", Sort.Direction.ASC));
    }

    /** Every job we have seen on this board, open and closed. */
    List<Job> findByBoard(String boardId) {
        return mongo.find(Query.query(Criteria.where("boardId").is(boardId)), Job.class);
    }

    /**
     * Saves all changes in one round trip. Saving the same changes again changes nothing, because Kafka can hand us
     * the same poll twice.
     */
    void save(JobChanges changes) {
        if (changes.isEmpty()) {
            return; // MongoDB refuses an empty bulk operation, and most polls change nothing.
        }
        // UNORDERED: every operation touches a different job, so MongoDB may run them in any order.
        var bulk = mongo.bulkOps(BulkMode.UNORDERED, Job.class);
        for (Job job : changes.opened()) {
            var update = new Update()
                    .set("boardId", job.boardId())
                    .set("companyId", job.companyId())
                    .set("externalId", job.externalId())
                    .set("title", job.title())
                    .set("location", job.location())
                    .set("url", job.url())
                    .set("postedAt", job.postedAt())
                    .set("status", JobStatus.OPEN)
                    // Only for a new job: a job that is back, or saved twice, keeps the time we first saw it.
                    .setOnInsert("firstSeenAt", job.firstSeenAt());
            bulk.upsert(byFingerprint(job), update);
        }
        for (Job job : changes.closed()) {
            // The job is already stored, so only its status changes.
            bulk.updateOne(byFingerprint(job), new Update().set("status", JobStatus.CLOSED));
        }
        bulk.execute();
    }

    private static Query byFingerprint(Job job) {
        return Query.query(Criteria.where("_id").is(job.fingerprint()));
    }
}
