/* 
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2024, 2025
 * 
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not 
 * use this file except in compliance with the License. You may obtain a copy 
 * of the License at 
 * 
 *   http://www.apache.org/licenses/LICENSE-2.0 
 *   
 * Unless required by applicable law or agreed to in writing, software 
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT 
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the 
 * License for the specific language governing permissions and limitations 
 * under the License.
 * 
 */

package org.quartz.spi;

import java.util.Date;

import org.quartz.JobKey;
import org.quartz.SchedulerException;
import org.quartz.Trigger;

/**
 * An interface to be used by <code>JobStore</code> instances in order to
 * communicate signals back to the <code>QuartzScheduler</code>.
 * 
 * @author jhouse
 */
public interface SchedulerSignaler {

    /*
     * ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
     * 
     * Interface.
     * 
     * ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
     */

    void notifyTriggerListenersMisfired(Trigger trigger);

    void notifySchedulerListenersFinalized(Trigger trigger);

    void notifySchedulerListenersJobDeleted(JobKey jobKey);

    void signalSchedulingChange(long candidateNewNextFireTime);

    /**
     * Returns the current scheduling time.
     *
     * <p>The default preserves compatibility for third-party signaler
     * implementations. Quartz's own implementation delegates to the configured
     * {@link TimeBroker}.</p>
     */
    default Date getCurrentTime() throws SchedulerException {
        return new Date();
    }

    void notifySchedulerListenersError(String string, SchedulerException jpe);

    /**
     * Notify all registered <code>{@link org.quartz.ClusterListener}</code>s that a
     * cluster node has failed.
     *
     * <p>This method is called after failed-node recovery has been committed and
     * database locks have been released. The default implementation does nothing
     * to preserve binary compatibility with third-party implementations; custom
     * signaler implementations must override this method if cluster listeners
     * should receive notifications.</p>
     *
     * <p>Listener callbacks are dispatched synchronously from this method and
     * must be very short-running and non-blocking; see
     * {@link org.quartz.ClusterListener} for details.</p>
     *
     * @param failedInstanceId the scheduler instance ID of the failed cluster node
     */
    default void notifyClusterListenersNodeFailed(String failedInstanceId) {
    }
}
