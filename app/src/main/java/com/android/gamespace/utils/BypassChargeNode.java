/* SPDX-License-Identifier: Apache-2.0 */
package com.android.gamespace.utils;

import java.io.IOException;

final class BypassChargeNode {
    interface Node {
        String read() throws IOException;
        void write(String value) throws IOException;
    }

    interface Journal {
        boolean isPending();
        boolean save();
        boolean clear();
    }

    private final Node node;
    private final Journal journal;
    private final String enabled;
    private final String disabled;

    BypassChargeNode(Node node, Journal journal, String enabled, String disabled) {
        this.node = node;
        this.journal = journal;
        this.enabled = enabled;
        this.disabled = disabled;
    }

    synchronized void update(boolean sessionActive, boolean plugged, boolean preferenceEnabled,
            boolean manualChargingControl) throws IOException {
        if (sessionActive && plugged && preferenceEnabled && !manualChargingControl) {
            enable();
        } else {
            restore();
        }
    }

    synchronized boolean enable() throws IOException {
        String current = node.read();
        if (journal.isPending()) {
            return enabled.equals(current);
        }
        // An existing hold belongs to another charging controller.
        if (!disabled.equals(current)) return false;
        if (!journal.save()) throw new IOException("Could not save bypass recovery state");
        try {
            node.write(enabled);
            if (!enabled.equals(node.read())) {
                throw new IOException("Bypass enable readback did not match");
            }
            return true;
        } catch (IOException e) {
            try {
                restore();
            } catch (IOException recoveryError) {
                e.addSuppressed(recoveryError);
            }
            throw e;
        }
    }

    synchronized void restore() throws IOException {
        if (!journal.isPending()) return;
        if (enabled.equals(node.read())) {
            node.write(disabled);
            if (!disabled.equals(node.read())) {
                throw new IOException("Bypass disable readback did not match");
            }
        }
        if (!journal.clear()) throw new IOException("Could not clear bypass recovery state");
    }
}
