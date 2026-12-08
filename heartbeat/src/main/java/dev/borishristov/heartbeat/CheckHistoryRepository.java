package dev.borishristov.heartbeat;

import org.springframework.data.mongodb.repository.MongoRepository;
import java.util.List;

public interface CheckHistoryRepository
        extends MongoRepository<CheckHistory, String> {

    List<CheckHistory> findByMonitorIdOrderByCheckedAtDesc(
            String monitorId
    );
}
