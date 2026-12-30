/*
 * All content copyright Terracotta, Inc., unless otherwise indicated. All rights reserved.
 * Copyright IBM Corp. 2024, 2025, 2026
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

/**
 * The interface to be implemented by classes that want to be informed when a
 * cluster node fails in a clustered Quartz environment.
 *
 * <p>
 * In cluster mode, when a node fails or a failed/orphaned instance is recovered,
 * registered ClusterListeners will be notified with the ID of the failed
 * instance.
 * </p>
 *
 * <p>
 * Cluster listeners are supported by the JDBC-backed clustered job stores that
 * extend {@link org.quartz.impl.jdbcjobstore.JobStoreSupport} (such as
 * {@link org.quartz.impl.jdbcjobstore.JobStoreTX} and
 * {@link org.quartz.impl.jdbcjobstore.JobStoreCMT}). Custom {@code JobStore}
 * implementations are responsible for calling
 * {@link org.quartz.spi.SchedulerSignaler#notifyClusterListenersNodeFailed(String)}
 * themselves. Additionally, a custom {@code SchedulerSignaler} implementation
 * that does not override that method will not deliver notifications.
 * </p>
 *
 * <p>
 * Notifications are delivered synchronously on the cluster manager thread after
 * failed-node recovery has been committed and database locks have been released.
 * Implementations must therefore be very short-running and non-blocking. A slow
 * listener delays cluster check-in and can cause this scheduler instance to be
 * considered failed by other nodes. Long-running work, such as network I/O or
 * alert delivery, should be handed off to another thread or executor.
 * </p>
 *
 * @see ListenerManager#addClusterListener(ClusterListener)
 * @see ListenerManager#removeClusterListener(String)
 */
public interface ClusterListener {

    /*
     * ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
     *
     * Interface.
     *
     * ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
     */

    /**
     * <p>
     * Get the name of the <code>ClusterListener</code>.
     * </p>
     */
    String getName();

    /**
     * <p>
     * Called by the <code>{@link Scheduler}</code> when a cluster node has been
     * detected as failed. This method is only invoked in clustered environments,
     * when the cluster manager of this scheduler instance recovers a failed or
     * orphaned scheduler instance (for example, a node that has missed its
     * check-in deadline or left orphaned fired triggers during first check-in).
     * </p>
     *
     * <p>
     * The callback is made after failed-node recovery has been committed and the
     * database locks have been released. Implementations must be very
     * short-running and non-blocking; see the class-level documentation.
     * </p>
     *
     * <p>
     * The <code>failedInstanceId</code> parameter contains the scheduler instance
     * ID of the node that has failed. This can be used to identify which node
     * in the cluster is no longer active.
     * </p>
     *
     * @param failedInstanceId the scheduler instance ID of the failed cluster node
     */
    void clusterNodeFailed(String failedInstanceId);

}
