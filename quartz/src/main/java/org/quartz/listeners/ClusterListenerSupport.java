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

package org.quartz.listeners;

import org.quartz.ClusterListener;

/**
 * A helpful abstract base class for implementors of
 * <code>{@link ClusterListener}</code>.
 *
 * <p>
 * The implementations of this class only override methods they are interested
 * in receiving, while adhering to the contract of
 * <code>{@link ClusterListener}</code>.
 * </p>
 *
 * <p>
 * You are required to implement <code>{@link ClusterListener#getName()}</code>
 * to return the unique name of your <code>ClusterListener</code>.
 * </p>
 *
 * <p>
 * As with {@link ClusterListener}, implementations of
 * {@link #clusterNodeFailed(String)} must be very short-running and
 * non-blocking because notifications are delivered synchronously on the cluster
 * manager thread. Delegate long-running work to another thread or executor.
 * </p>
 *
 * @see ClusterListener
 */
public abstract class ClusterListenerSupport implements ClusterListener {

    @Override
    public void clusterNodeFailed(String failedInstanceId) {
        // do nothing by default
    }
}
