package cn.lunadeer.dominion.cache.server;

import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static cn.lunadeer.dominion.cache.CacheManager.UPDATE_INTERVAL;

public abstract class Cache {

    public void load() {
        if (getLastTaskTimeStamp() + UPDATE_INTERVAL < System.currentTimeMillis()) {
            XLogger.debug("run loadExecution immediately");
            resetLastTaskTimeStamp();
            try {
                loadExecution();
            } catch (Exception e) {
                XLogger.error(e);
            }
        } else {
            scheduleLoad();
        }
    }

    public void delete(Integer idToDelete) {
        // A deletion changes protection immediately: a removed dominion must stop
        // matching lookups right away instead of waiting for the throttled full reload.
        resetLastTaskTimeStamp();
        try {
            deleteExecution(idToDelete);
        } catch (Exception e) {
            XLogger.error(e);
        }
    }

    private void scheduleLoad() {
        if (!taskScheduled.compareAndSet(false, true)) return;
        XLogger.debug("schedule loadExecution");
        Scheduler.runTaskLaterAsync(() -> {
                    XLogger.debug("scheduled loadExecution run");
                    try {
                        resetLastTaskTimeStamp();
                        loadExecution();
                    } catch (Exception e) {
                        XLogger.error(e);
                    } finally {
                        taskScheduled.set(false);
                    }
                },
                getTaskScheduledDelayTick());
    }

    public void load(Integer idToLoad) {
        // Single-record loads are cheap and drive security-relevant state (creation,
        // resize, ownership transfer), so they must apply immediately rather than be
        // coalesced into a deferred full reload.
        resetLastTaskTimeStamp();
        try {
            loadExecution(idToLoad);
        } catch (Exception e) {
            XLogger.error(e);
        }
    }

    abstract void loadExecution() throws Exception;

    abstract void loadExecution(Integer idToLoad) throws Exception;

    abstract void deleteExecution(Integer idToDelete) throws Exception;


    private final AtomicLong lastTask = new AtomicLong(0);
    private final AtomicBoolean taskScheduled = new AtomicBoolean(false);

    private Long getLastTaskTimeStamp() {
        return lastTask.get();
    }

    private void resetLastTaskTimeStamp() {
        lastTask.set(System.currentTimeMillis());
    }

    private long getTaskScheduledDelayTick() {
        return (UPDATE_INTERVAL - (System.currentTimeMillis() - getLastTaskTimeStamp())) / 1000 * 20L;
    }

}
