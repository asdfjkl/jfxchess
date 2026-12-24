/* JFXChess - A Chess Graphical User Interface
 * Copyright (C) 2020-2026 Dominik Klein
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation; either version 2
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */

package org.asdfjkl.jfxchess.gui;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.plaf.UIResource;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.awt.dnd.InvalidDnDOperationException;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.awt.event.ContainerListener;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

// Window-wide OS file drag-and-drop adapter for chess databases.
//
//   OS drag -> child (inactive non-UIResource DropTarget) -> bubbles to JFrame
//           -> FileDropTarget -> dropComplete(true) -> invokeLater(onDrop)
final class FileDropTarget {

    private static final List<String> SUPPORTED_EXTENSIONS = List.of(
            ".pgn",
            ".si5",
            ".cbh",
            ".2cbh"
    );

    private enum DragDecision {
        UNDECIDED,
        ACCEPT,
        REJECT
    }

    private static final String URI_LIST_MIME = "text/uri-list;class=java.lang.String";
    private static final String URI_COMMENT_PREFIX = "#";
    private static final String FILE_URI_SCHEME = "file";
    private static final String FILE_URI_PREFIX = "file://";
    private static final String LOCALHOST_AUTHORITY = "localhost";
    private static final DataFlavor URI_LIST_FLAVOR = createUriListFlavor();

    private final JFrame frame;
    private final Consumer<File> onFileDropped;
    private final ContainerListener subtreeListener = new ContainerAdapter() {
        @Override
        public void componentAdded(ContainerEvent event) {
            attachSubtree(event.getChild());
        }

        @Override
        public void componentRemoved(ContainerEvent event) {
            detachSubtree(event.getChild());
        }
    };

    private FileDropTarget(JFrame frame, Consumer<File> onFileDropped) {
        this.frame = Objects.requireNonNull(frame, "frame");
        this.onFileDropped = Objects.requireNonNull(onFileDropped, "onFileDropped");
    }

    // Install a single active DropTarget on frame and neutralize child Swing targets.
    static FileDropTarget install(JFrame frame, Consumer<File> onFileDropped) {
        FileDropTarget target = new FileDropTarget(frame, onFileDropped);
        if (GraphicsEnvironment.isHeadless()) {
            return target;
        }

        int acceptedOps = DnDConstants.ACTION_COPY | DnDConstants.ACTION_LINK;
        new DropTarget(frame, acceptedOps, target.new FrameDropListener(), true);
        target.attachSubtree(frame);
        return target;
    }

    // Re-scan a component subtree (e.g. after Look & Feel switch) so no UIResource target intercepts drops.
    void refresh(Component root) {
        if (GraphicsEnvironment.isHeadless() || root == null) {
            return;
        }
        attachSubtree(root);
    }

    // Resolve exactly one supported database file from Transferable, or null if 0 or >1 match.
    static File resolveDropFile(Transferable transferable) {
        if (transferable == null) {
            return null;
        }
        return findSupportedFile(extractFiles(transferable));
    }

    private void handleDrop(DropTargetDropEvent event) {
        if (isBlockedByModal()) {
            event.rejectDrop();
            return;
        }

        int action = resolveDropAction(event.getSourceActions());
        if (action == DnDConstants.ACTION_NONE || !hasFileFlavor(event)) {
            event.rejectDrop();
            return;
        }

        event.acceptDrop(action);

        File targetFile;
        try {
            targetFile = resolveDropFile(event.getTransferable());
        } catch (RuntimeException ex) {
            event.dropComplete(false);
            return;
        }

        if (targetFile == null) {
            event.dropComplete(false);
            return;
        }

        // Complete drop synchronously before opening modal scan progress on the next EDT tick.
        event.dropComplete(true);

        SwingUtilities.invokeLater(() -> {
            if (isBlockedByModal()) {
                return;
            }
            frame.toFront();
            onFileDropped.accept(targetFile);
        });
    }

    // Reject drag/drop while frame is disabled or blocked by a visible modal dialog.
    private boolean isBlockedByModal() {
        if (!frame.isEnabled()) {
            return true;
        }

        for (Window window : Window.getWindows()) {
            if (!(window instanceof Dialog dialog) || !dialog.isShowing() || !dialog.isModal()) {
                continue;
            }

            Dialog.ModalityType type = dialog.getModalityType();
            if (type == Dialog.ModalityType.APPLICATION_MODAL
                    || type == Dialog.ModalityType.TOOLKIT_MODAL) {
                return true;
            }
            if (isOwnedByFrame(dialog)) {
                return true;
            }
        }
        return false;
    }

    private boolean isOwnedByFrame(Window window) {
        Window owner = window.getOwner();
        while (owner != null) {
            if (owner == frame) {
                return true;
            }
            owner = owner.getOwner();
        }
        return false;
    }

    private void attachSubtree(Component comp) {
        if (comp == null) {
            return;
        }

        if (comp != frame) {
            neutralizeDropTarget(comp);
        }

        if (!(comp instanceof Container container)) {
            return;
        }

        container.removeContainerListener(subtreeListener);
        container.addContainerListener(subtreeListener);

        for (Component child : container.getComponents()) {
            attachSubtree(child);
        }
    }

    private void detachSubtree(Component comp) {
        if (!(comp instanceof Container container)) {
            return;
        }

        container.removeContainerListener(subtreeListener);
        for (Component child : container.getComponents()) {
            detachSubtree(child);
        }
    }

    // Replace Swing UIResource SwingDropTargets (JEditorPane, JTable) with an inactive
    // non-UIResource DropTarget so drags bubble up to JFrame and survive updateUI().
    private void neutralizeDropTarget(Component comp) {
        DropTarget existing = comp.getDropTarget();
        if (!(existing instanceof UIResource)) {
            return;
        }
        new DropTarget(comp, DnDConstants.ACTION_NONE, null, false);
    }

    private static int resolveDropAction(int sourceActions) {
        if ((sourceActions & DnDConstants.ACTION_COPY) != 0) {
            return DnDConstants.ACTION_COPY;
        }
        if ((sourceActions & DnDConstants.ACTION_LINK) != 0) {
            return DnDConstants.ACTION_LINK;
        }
        return DnDConstants.ACTION_NONE;
    }

    private static boolean hasFileFlavor(DropTargetDragEvent event) {
        if (event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            return true;
        }
        return URI_LIST_FLAVOR != null && event.isDataFlavorSupported(URI_LIST_FLAVOR);
    }

    private static boolean hasFileFlavor(DropTargetDropEvent event) {
        if (event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            return true;
        }
        return URI_LIST_FLAVOR != null && event.isDataFlavorSupported(URI_LIST_FLAVOR);
    }

    private static List<File> extractFiles(Transferable transferable) {
        InvalidDnDOperationException deferredEx = null;
        if (transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            try {
                List<File> files = extractFileList(transferable);
                if (!files.isEmpty()) {
                    return files;
                }
            } catch (InvalidDnDOperationException ex) {
                deferredEx = ex;
            }
        }
        if (URI_LIST_FLAVOR != null && transferable.isDataFlavorSupported(URI_LIST_FLAVOR)) {
            List<File> uriFiles = extractUriFiles(transferable);
            if (!uriFiles.isEmpty()) {
                return uriFiles;
            }
        }
        if (deferredEx != null) {
            throw deferredEx;
        }
        return List.of();
    }

    private static List<File> extractFileList(Transferable transferable) {
        try {
            Object data = transferable.getTransferData(DataFlavor.javaFileListFlavor);
            if (!(data instanceof List<?> rawList)) {
                return List.of();
            }

            List<File> files = new ArrayList<>(rawList.size());
            for (Object item : rawList) {
                if (item instanceof File file) {
                    files.add(file);
                }
            }
            return files;
        } catch (UnsupportedFlavorException | IOException ignored) {
            return List.of();
        }
    }

    private static List<File> extractUriFiles(Transferable transferable) {
        try {
            Object data = transferable.getTransferData(URI_LIST_FLAVOR);
            if (!(data instanceof String rawList)) {
                return List.of();
            }
            return parseUriList(rawList);
        } catch (UnsupportedFlavorException | IOException ignored) {
            return List.of();
        }
    }

    // Decode RFC 2483 text/uri-list payloads used by Linux file managers.
    private static List<File> parseUriList(String rawList) {
        if (rawList == null || rawList.isEmpty()) {
            return List.of();
        }

        List<File> files = new ArrayList<>();
        for (String line : rawList.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith(URI_COMMENT_PREFIX)) {
                continue;
            }

            try {
                URI uri = new URI(trimmed);
                if (!FILE_URI_SCHEME.equalsIgnoreCase(uri.getScheme())) {
                    continue;
                }
                if (LOCALHOST_AUTHORITY.equalsIgnoreCase(uri.getAuthority())) {
                    String rawPath = uri.getRawPath();
                    if (rawPath == null || rawPath.isEmpty()) {
                        continue;
                    }
                    uri = new URI(FILE_URI_PREFIX + rawPath);
                }
                files.add(Path.of(uri).toFile());
            } catch (URISyntaxException | IllegalArgumentException ignored) {
                // Skip malformed or non-local URIs.
            }
        }
        return files;
    }

    private static File findSupportedFile(List<File> files) {
        if (files == null || files.isEmpty()) {
            return null;
        }

        File match = null;
        for (File file : files) {
            if (!isSupportedFile(file)) {
                continue;
            }
            if (match != null) {
                return null;
            }
            match = file;
        }
        return match;
    }

    private static boolean isSupportedFile(File file) {
        if (file == null || !file.isFile()) {
            return false;
        }

        String lowerName = file.getName().toLowerCase(Locale.ROOT);
        for (String ext : SUPPORTED_EXTENSIONS) {
            if (lowerName.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    private static DataFlavor createUriListFlavor() {
        try {
            return new DataFlavor(URI_LIST_MIME);
        } catch (ClassNotFoundException ignored) {
            return null;
        }
    }

    private final class FrameDropListener extends DropTargetAdapter {

        private DragDecision cachedDecision = DragDecision.UNDECIDED;
        private int cachedAction = DnDConstants.ACTION_NONE;

        @Override
        public void dragEnter(DropTargetDragEvent event) {
            evaluateDrag(event);
            applyCachedDecision(event);
        }

        @Override
        public void dragOver(DropTargetDragEvent event) {
            if (isBlockedByModal()) {
                event.rejectDrag();
                return;
            }
            if (cachedDecision == DragDecision.UNDECIDED) {
                evaluateDrag(event);
            }
            applyCachedDecision(event);
        }

        @Override
        public void dropActionChanged(DropTargetDragEvent event) {
            if (isBlockedByModal()) {
                clearCache();
                event.rejectDrag();
                return;
            }
            if (cachedDecision == DragDecision.UNDECIDED) {
                evaluateDrag(event);
            } else if (cachedDecision == DragDecision.ACCEPT) {
                int action = resolveDropAction(event.getSourceActions());
                cachedAction = action;
                if (action == DnDConstants.ACTION_NONE) {
                    cachedDecision = DragDecision.REJECT;
                }
            }
            applyCachedDecision(event);
        }

        @Override
        public void dragExit(DropTargetEvent event) {
            clearCache();
        }

        @Override
        public void drop(DropTargetDropEvent event) {
            clearCache();
            handleDrop(event);
        }

        private void evaluateDrag(DropTargetDragEvent event) {
            if (isBlockedByModal()) {
                cachedDecision = DragDecision.REJECT;
                cachedAction = DnDConstants.ACTION_NONE;
                return;
            }

            int action = resolveDropAction(event.getSourceActions());
            if (action == DnDConstants.ACTION_NONE || !hasFileFlavor(event)) {
                cachedDecision = DragDecision.REJECT;
                cachedAction = DnDConstants.ACTION_NONE;
                return;
            }

            try {
                File candidate = resolveDropFile(event.getTransferable());
                if (candidate == null) {
                    cachedDecision = DragDecision.REJECT;
                    cachedAction = DnDConstants.ACTION_NONE;
                    return;
                }
                cachedDecision = DragDecision.ACCEPT;
                cachedAction = action;
            } catch (InvalidDnDOperationException deferredByPlatform) {
                // Some X11/macOS backends withhold Transferable data until drop().
                cachedDecision = DragDecision.ACCEPT;
                cachedAction = action;
            }
        }

        private void applyCachedDecision(DropTargetDragEvent event) {
            if (cachedDecision == DragDecision.ACCEPT && cachedAction != DnDConstants.ACTION_NONE) {
                event.acceptDrag(cachedAction);
            } else {
                event.rejectDrag();
            }
        }

        private void clearCache() {
            cachedDecision = DragDecision.UNDECIDED;
            cachedAction = DnDConstants.ACTION_NONE;
        }
    }
}
