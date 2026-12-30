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

package org.quartz;

import java.util.List;

/**
 * Client programs may be interested in the 'listener' interfaces that are
 * available from Quartz. The <code>{@link JobListener}</code> interface
 * provides notifications of <code>Job</code> executions. The 
 * <code>{@link TriggerListener}</code> interface provides notifications of 
 * <code>Trigger</code> firings. The <code>{@link SchedulerListener}</code>
 * interface provides notifications of <code>Scheduler</code> events and
 * errors. The <code>{@link ClusterListener}</code> interface provides
 * notifications when a node in a clustered scheduler is detected as failed or
 * orphaned. Listeners can be associated with local schedulers through the
 * {@link ListenerManager} interface.
 *
 * <p>Listener registration order is preserved, and hence notification of listeners
 * will be in the order in which they were registered.</p>
 *
 * <p>Cluster listener notifications are delivered synchronously on the cluster
 * manager thread, so cluster listeners must be very short-running and
 * non-blocking. Cluster listeners are only supported by clustered job stores
 * based on {@link org.quartz.impl.jdbcjobstore.JobStoreSupport}; see
 * {@link ClusterListener} for details.</p>
 * 
 * @author jhouse
 * @since 2.0 - previously listeners were managed directly on the Scheduler interface.
 */
public interface ListenerManager {

    /**
     * Add the given <code>{@link JobListener}</code> to the <code>Scheduler</code>,
     * and register it to receive events for all Jobs.
     * 
     * Because no matchers are provided, the <code>EverythingMatcher</code> will be used.
     * 
     * @see Matcher
     * @see org.quartz.impl.matchers.EverythingMatcher
     */
    void addJobListener(JobListener jobListener);

    /**
     * Add the given <code>{@link JobListener}</code> to the <code>Scheduler</code>,
     * and register it to receive events for Jobs that are matched by the
     * given Matcher.
     * 
     * If no matchers are provided, the <code>EverythingMatcher</code> will be used.
     * 
     * @see Matcher
     * @see org.quartz.impl.matchers.EverythingMatcher
     */
    void addJobListener(JobListener jobListener, Matcher<JobKey> matcher);

    /**
     * Add the given <code>{@link JobListener}</code> to the <code>Scheduler</code>,
     * and register it to receive events for Jobs that are matched by ANY of the
     * given Matchers.
     * 
     * If no matchers are provided, the <code>EverythingMatcher</code> will be used.
     * 
     * @see Matcher
     * @see org.quartz.impl.matchers.EverythingMatcher
     */
    void addJobListener(JobListener jobListener, Matcher<JobKey>... matchers);

    /**
     * Add the given <code>{@link JobListener}</code> to the <code>Scheduler</code>,
     * and register it to receive events for Jobs that are matched by ANY of the
     * given Matchers.
     * 
     * If no matchers are provided, the <code>EverythingMatcher</code> will be used.
     * 
     * @see Matcher
     * @see org.quartz.impl.matchers.EverythingMatcher
     */
    void addJobListener(JobListener jobListener, List<Matcher<JobKey>> matchers);

    /**
     * Add the given Matcher to the set of matchers for which the listener
     * will receive events if ANY of the matchers match.
     *  
     * @param listenerName the name of the listener to add the matcher to
     * @param matcher the additional matcher to apply for selecting events
     * @return true if the identified listener was found and updated
     */
    boolean addJobListenerMatcher(String listenerName, Matcher<JobKey> matcher);

    /**
     * Remove the given Matcher to the set of matchers for which the listener
     * will receive events if ANY of the matchers match.
     *  
     * @param listenerName the name of the listener to add the matcher to
     * @param matcher the additional matcher to apply for selecting events
     * @return true if the given matcher was found and removed from the listener's list of matchers
     */
    boolean removeJobListenerMatcher(String listenerName, Matcher<JobKey> matcher);

    /**
     * Set the set of Matchers for which the listener
     * will receive events if ANY of the matchers match.
     * 
     * <p>Removes any existing matchers for the identified listener!</p>
     *  
     * @param listenerName the name of the listener to add the matcher to
     * @param matchers the matchers to apply for selecting events
     * @return true if the given matcher was found and removed from the listener's list of matchers
     */
    boolean setJobListenerMatchers(String listenerName, List<Matcher<JobKey>> matchers);

    /**
     * Get the set of Matchers for which the listener
     * will receive events if ANY of the matchers match.
     * 
     *  
     * @param listenerName the name of the listener to add the matcher to
     * @return the matchers registered for selecting events for the identified listener
     */
    List<Matcher<JobKey>> getJobListenerMatchers(String listenerName);

    /**
     * Remove the identified <code>{@link JobListener}</code> from the <code>Scheduler</code>.
     * 
     * @return true if the identified listener was found in the list, and
     *         removed.
     */
    boolean removeJobListener(String name);

    /**
     * Get a List containing all of the <code>{@link JobListener}</code>s in
     * the <code>Scheduler</code>, in the order in which they were registered.
     */
    List<JobListener> getJobListeners();

    /**
     * Get the <code>{@link JobListener}</code> that has the given name.
     */
    JobListener getJobListener(String name);

    /**
     * Add the given <code>{@link TriggerListener}</code> to the <code>Scheduler</code>,
     * and register it to receive events for all Triggers.
     * 
     * Because no matcher is provided, the <code>EverythingMatcher</code> will be used.
     * 
     * @see Matcher
     * @see org.quartz.impl.matchers.EverythingMatcher
     */
    void addTriggerListener(TriggerListener triggerListener);
    
    /**
     * Add the given <code>{@link TriggerListener}</code> to the <code>Scheduler</code>,
     * and register it to receive events for Triggers that are matched by the
     * given Matcher.
     * 
     * If no matcher is provided, the <code>EverythingMatcher</code> will be used.
     * 
     * @see Matcher
     * @see org.quartz.impl.matchers.EverythingMatcher
     */
    void addTriggerListener(TriggerListener triggerListener, Matcher<TriggerKey> matcher);
    
    /**
     * Add the given <code>{@link TriggerListener}</code> to the <code>Scheduler</code>,
     * and register it to receive events for Triggers that are matched by ANY of the
     * given Matchers.
     * 
     * If no matcher is provided, the <code>EverythingMatcher</code> will be used.
     * 
     * @see Matcher
     * @see org.quartz.impl.matchers.EverythingMatcher
     */
    void addTriggerListener(TriggerListener triggerListener, Matcher<TriggerKey>... matchers);

    /**
     * Add the given <code>{@link TriggerListener}</code> to the <code>Scheduler</code>,
     * and register it to receive events for Triggers that are matched by ANY of the
     * given Matchers.
     * 
     * If no matcher is provided, the <code>EverythingMatcher</code> will be used.
     * 
     * @see Matcher
     * @see org.quartz.impl.matchers.EverythingMatcher
     */
    void addTriggerListener(TriggerListener triggerListener, List<Matcher<TriggerKey>> matchers);

    /**
     * Add the given Matcher to the set of matchers for which the listener
     * will receive events if ANY of the matchers match.
     *  
     * @param listenerName the name of the listener to add the matcher to
     * @param matcher the additional matcher to apply for selecting events
     * @return true if the identified listener was found and updated
     */
    boolean addTriggerListenerMatcher(String listenerName, Matcher<TriggerKey> matcher);

    /**
     * Remove the given Matcher to the set of matchers for which the listener
     * will receive events if ANY of the matchers match.
     *  
     * @param listenerName the name of the listener to add the matcher to
     * @param matcher the additional matcher to apply for selecting events
     * @return true if the given matcher was found and removed from the listener's list of matchers
     */
    boolean removeTriggerListenerMatcher(String listenerName, Matcher<TriggerKey> matcher);

    /**
     * Set the set of Matchers for which the listener
     * will receive events if ANY of the matchers match.
     * 
     * <p>Removes any existing matchers for the identified listener!</p>
     *  
     * @param listenerName the name of the listener to add the matcher to
     * @param matchers the matchers to apply for selecting events
     * @return true if the given matcher was found and removed from the listener's list of matchers
     */
    boolean setTriggerListenerMatchers(String listenerName, List<Matcher<TriggerKey>> matchers);

    /**
     * Get the set of Matchers for which the listener
     * will receive events if ANY of the matchers match.
     * 
     *  
     * @param listenerName the name of the listener to add the matcher to
     * @return the matchers registered for selecting events for the identified listener
     */
    List<Matcher<TriggerKey>> getTriggerListenerMatchers(String listenerName);

    /**
     * Remove the identified <code>{@link TriggerListener}</code> from the <code>Scheduler</code>.
     * 
     * @return true if the identified listener was found in the list, and
     *         removed.
     */
    boolean removeTriggerListener(String name);

    /**
     * Get a List containing all of the <code>{@link TriggerListener}</code>s 
     * in the <code>Scheduler</code>, in the order in which they were registered.
     */
    List<TriggerListener> getTriggerListeners();

    /**
     * Get the <code>{@link TriggerListener}</code> that has the given name.
     */
    TriggerListener getTriggerListener(String name);

    /**
     * Register the given <code>{@link SchedulerListener}</code> with the
     * <code>Scheduler</code>.
     */
    void addSchedulerListener(SchedulerListener schedulerListener);

    /**
     * Remove the given <code>{@link SchedulerListener}</code> from the
     * <code>Scheduler</code>.
     * 
     * @return true if the identified listener was found in the list, and
     *         removed.
     */
    boolean removeSchedulerListener(SchedulerListener schedulerListener);

    /**
     * Get a List containing all of the <code>{@link SchedulerListener}</code>s
     * registered with the <code>Scheduler</code>, in the order in which they were registered.
     */
    List<SchedulerListener> getSchedulerListeners();

    /**
     * Add the given <code>{@link ClusterListener}</code> to the <code>Scheduler</code>.
     *
     * <p>The listener name must be non-null and non-empty. If a cluster listener
     * with the same name is already registered, it is replaced.</p>
     *
     * <p>Cluster listener notifications are delivered synchronously on the
     * cluster manager thread, so listeners must be very short-running and
     * non-blocking. Cluster listeners are only supported by clustered job stores
     * based on {@link org.quartz.impl.jdbcjobstore.JobStoreSupport}; see
     * {@link ClusterListener} for details.</p>
     *
     * @throws UnsupportedOperationException if cluster listeners are not supported
     * @see ClusterListener
     */
    default void addClusterListener(ClusterListener clusterListener) {
        throw new UnsupportedOperationException("Cluster listeners are not supported by this ListenerManager");
    }

    /**
     * Remove the identified <code>{@link ClusterListener}</code> from the <code>Scheduler</code>.
     *
     * @return true if the identified listener was found in the list, and
     *         removed.
     */
    default boolean removeClusterListener(String name) {
        return false;
    }

    /**
     * Get a List containing all of the <code>{@link ClusterListener}</code>s
     * in the <code>Scheduler</code>, in the order in which they were registered.
     */
    default List<ClusterListener> getClusterListeners() {
        return java.util.Collections.emptyList();
    }

    /**
     * Get the <code>{@link ClusterListener}</code> that has the given name.
     */
    default ClusterListener getClusterListener(String name) {
        return null;
    }

}
