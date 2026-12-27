/*
 * Copyright 2026 Morphe.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches.components;

import androidx.annotation.Nullable;

import com.google.protobuf.MessageLite;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

import app.morphe.extension.shared.innertube.BrowseResponseOuterClass.BrowseTab;
import app.morphe.extension.shared.innertube.BrowseResponseOuterClass.TabRenderer;
import app.morphe.extension.shared.innertube.GuideResponseOuterClass.BrowseEndpoint;
import app.morphe.extension.shared.innertube.GuideResponseOuterClass.NavigationEndpoint;
import app.morphe.extension.youtube.patches.ClassicSubscriptionsLayoutPatch;
import app.morphe.extension.youtube.patches.utils.ProtoNode;

/**
 * Pure, Android-free Shorts detection and removal helpers used across tabs, commands,
 * and Litho/RenderNext elements.
 */
final class ShortsBlocker {
    static final byte[] EMPTY_BYTE_ARRAY = new byte[0];

    private static final int SHORTS_TAB_PARAMS_LABEL_FIELD = 2;
    private static final int MAX_SHALLOW_ELEMENT_DEPTH = 6;
    private static final int ELEMENT_TYPE_FIELD = 1;
    private static final int COMPONENT_TYPE_FIELD = 168777401;
    private static final int TEMPLATE_CONFIG_FIELD = 3;
    private static final int URI_TEMPLATE_CONFIG_FIELD = 172035250;
    private static final int URI_TEMPLATE_URI_FIELD = 1;
    private static final int COMPONENT_MODEL_FIELD = 5;
    private static final int ELEMENT_CHILDREN_FIELD = 3;
    private static final int HORIZONTAL_SHELF_MODEL_FIELD = 312131490;
    private static final int HORIZONTAL_SHELF_DATA_FIELD = 20;
    private static final int HORIZONTAL_SHELF_ITEMS_FIELD = 17;
    private static final int HORIZONTAL_SHELF_ITEM_ELEMENT_CONTAINER_FIELD = 2;
    private static final int ELEMENT_CONTAINER_HOLDER_FIELD = 36905;
    private static final int ELEMENT_HOLDER_ELEMENT_FIELD = 1;
    private static final int SHORTS_SHELF_MODEL_FIELD = 315733268;
    private static final int SHORTS_PIVOT_ITEM_MODEL_FIELD = 343516017;
    private static final int SHORTS_VIDEO_CELL_MODEL_FIELD = 519005951;
    private static final int YOUTUBE_MODEL_FIELD = 413471385;
    private static final int VIEW_MODEL_FIELD = 1;
    private static final int SHORTS_LOCKUP_VIEW_MODEL_FIELD = 518308277;
    private static final int COMMAND_WRAPPER_FIELD = 200453700;
    private static final int COMMAND_WRAPPER_INNER_FIELD = 1;
    private static final int REEL_WATCH_ENDPOINT_FIELD = 139608561;

    private static final int[] ELEMENT_URI_PATH = {
            ELEMENT_TYPE_FIELD, COMPONENT_TYPE_FIELD, TEMPLATE_CONFIG_FIELD,
            URI_TEMPLATE_CONFIG_FIELD, URI_TEMPLATE_URI_FIELD
    };
    private static final int[] ELEMENT_MODEL_PATH = {
            ELEMENT_TYPE_FIELD, COMPONENT_TYPE_FIELD, COMPONENT_MODEL_FIELD
    };
    private static final int[] HORIZONTAL_SHELF_DATA_PATH = {
            ELEMENT_TYPE_FIELD, COMPONENT_TYPE_FIELD, COMPONENT_MODEL_FIELD,
            HORIZONTAL_SHELF_MODEL_FIELD, HORIZONTAL_SHELF_DATA_FIELD
    };
    private static final int[] SHELF_ITEM_ELEMENT_PATH = {
            HORIZONTAL_SHELF_ITEM_ELEMENT_CONTAINER_FIELD, ELEMENT_CONTAINER_HOLDER_FIELD,
            ELEMENT_HOLDER_ELEMENT_FIELD
    };
    private static final String HORIZONTAL_SHELF_TEMPLATE = "horizontal_shelf.e";
    private static final String[] SHORTS_ELEMENT_TEMPLATES = {
            "shorts_video_cell.e",
            "shorts_shelf.e",
            "shorts_shelf_carousel.e",
            "shorts_lockup.e",
            "shorts_lockup_cell.e",
            "shorts_pivot_item.e",
            "inline_shorts",
            "shorts_grid",
            "reel_shelf"
    };
    static final String[] SHORTS_ELEMENT_SCAN_HINTS = {
            "shorts_video_cell.e",
            "shorts_shelf.e",
            "shorts_shelf_carousel.e",
            "shorts_lockup.e",
            "shorts_lockup_cell.e",
            "shorts_pivot_item.e",
            "inline_shorts",
            "shorts_grid",
            "reel_shelf",
            "horizontal_shelf.e",
            "lockup.e",
            "video_card.e",
            "compact_video.e"
    };

    private ShortsBlocker() {
    }

    static List<Object> filterBrowseTabs(List<Object> tabs) throws Exception {
        if (tabs == null || tabs.size() <= 1) {
            return tabs;
        }
        List<Object> filtered = new ArrayList<>(tabs.size());
        boolean removedAny = false;
        for (Object tab : tabs) {
            if (tab instanceof MessageLite messageLite) {
                TabRenderer tabRenderer = BrowseTab.parseFrom(messageLite.toByteArray()).getTabRenderer();
                if (isShortsTabRenderer(tabRenderer)) {
                    removedAny = true;
                    continue;
                }
            }
            filtered.add(tab);
        }
        if (!removedAny || filtered.isEmpty()) {
            return tabs;
        }
        return filtered;
    }

    static boolean isShortsTabRenderer(@Nullable TabRenderer tabRenderer) {
        if (tabRenderer == null) {
            return false;
        }
        String tabIdentifier = tabRenderer.getTabIdentifier();
        if (ClassicSubscriptionsLayoutPatch.SHORTS_BROWSE_ID.equals(tabIdentifier)
                || tabIdentifier.toUpperCase(Locale.ROOT).contains("SHORTS")) {
            return true;
        }
        if (isShortsTabTitle(tabRenderer.getTitle())) {
            return true;
        }
        return tabRenderer.hasEndpoint()
                && tabRenderer.getEndpoint().hasBrowseEndpoint()
                && isShortsBrowseEndpoint(tabRenderer.getEndpoint().getBrowseEndpoint());
    }

    static boolean isShortsTabTitle(@Nullable String title) {
        return title != null && "shorts".equals(title.trim().toLowerCase(Locale.ROOT));
    }

    static boolean isShortsBrowseEndpoint(@Nullable BrowseEndpoint endpoint) {
        if (endpoint == null) {
            return false;
        }
        if (ClassicSubscriptionsLayoutPatch.SHORTS_BROWSE_ID.equals(endpoint.getBrowseId())) {
            return true;
        }
        if (isShortsCanonicalUrl(endpoint.getCanonicalBaseUrl())) {
            return true;
        }
        return isShortsBrowseParams(endpoint.getParams());
    }

    static boolean isShortsCanonicalUrl(@Nullable String canonicalBaseUrl) {
        if (canonicalBaseUrl == null || canonicalBaseUrl.isEmpty()) {
            return false;
        }
        String path = canonicalBaseUrl.trim().toLowerCase(Locale.ROOT);
        int queryIdx = path.indexOf('?');
        if (queryIdx >= 0) {
            path = path.substring(0, queryIdx);
        }
        int hashIdx = path.indexOf('#');
        if (hashIdx >= 0) {
            path = path.substring(0, hashIdx);
        }
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path.equals("/shorts") || path.endsWith("/shorts");
    }

    static boolean isShortsBrowseParams(@Nullable String params) {
        if (params == null || params.isEmpty()) {
            return false;
        }
        try {
            String normalized = params
                    .replace("%3D", "=")
                    .replace("%3d", "=")
                    .replace("%2B", "+")
                    .replace("%2b", "+")
                    .replace("%2F", "/")
                    .replace("%2f", "/");
            byte[] decoded = Base64.getUrlDecoder().decode(normalized);
            List<ProtoNode> nodes = ProtoNode.parseShallow(decoded);
            ProtoNode labelField = ProtoNode.field(nodes, SHORTS_TAB_PARAMS_LABEL_FIELD);
            return labelField != null && "shorts".equalsIgnoreCase(labelField.decodeText());
        } catch (Exception ignored) {
            return false;
        }
    }

    static boolean isShortsCommandBytes(@Nullable byte[] bytes) {
        return isShortsCommandBytes(bytes, 0);
    }

    private static boolean isShortsCommandBytes(@Nullable byte[] bytes, int depth) {
        if (bytes == null || bytes.length == 0 || depth > 4) {
            return false;
        }
        try {
            NavigationEndpoint endpoint = NavigationEndpoint.parseFrom(bytes);
            if (endpoint.hasReelWatchEndpoint()) {
                return true;
            }
            if (endpoint.hasBrowseEndpoint() && isShortsBrowseEndpoint(endpoint.getBrowseEndpoint())) {
                return true;
            }
        } catch (Exception ignored) {
            // Fall through to shallow proto inspection below for wrapped commands.
        }
        List<ProtoNode> nodes = ProtoNode.parseShallow(bytes);
        if (nodes == null) {
            return false;
        }
        if (ProtoNode.field(nodes, REEL_WATCH_ENDPOINT_FIELD) != null) {
            return true;
        }
        ProtoNode wrapper = ProtoNode.field(nodes, COMMAND_WRAPPER_FIELD);
        if (wrapper != null) {
            ProtoNode inner = ProtoNode.field(wrapper.parseChildren(), COMMAND_WRAPPER_INNER_FIELD);
            if (inner != null && isShortsCommandBytes(inner.getPayload(), depth + 1)) {
                return true;
            }
        }
        return false;
    }

    static byte[] filterShortsElementBytes(@Nullable byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return bytes;
        }
        String elementText = new String(bytes, StandardCharsets.ISO_8859_1);
        boolean anyHint = false;
        for (String hint : SHORTS_ELEMENT_SCAN_HINTS) {
            if (elementText.contains(hint)) {
                anyHint = true;
                break;
            }
        }
        if (!anyHint) {
            return bytes;
        }
        return filterShortsElementBytes(bytes, elementText);
    }

    static byte[] filterShortsElementBytes(byte[] bytes, String elementText) {
        List<ProtoNode> element = ProtoNode.parseShallow(bytes);
        if (element == null) {
            return bytes;
        }

        if (isShortsElement(element, 0)) {
            return EMPTY_BYTE_ARRAY;
        }

        if (elementText.contains(HORIZONTAL_SHELF_TEMPLATE)) {
            byte[] filteredShelf = filterHorizontalShelf(element);
            if (filteredShelf != null) {
                return filteredShelf;
            }
        }

        return bytes;
    }

    @Nullable
    private static byte[] filterHorizontalShelf(List<ProtoNode> element) {
        List<ProtoNode> data = getFields(element, HORIZONTAL_SHELF_DATA_PATH);
        if (data == null) {
            return null;
        }

        int totalItems = 0;
        int removedItems = 0;
        List<ProtoNode> itemsCopy = new ArrayList<>();
        for (ProtoNode node : data) {
            if (node.getFieldNumber() == HORIZONTAL_SHELF_ITEMS_FIELD) {
                itemsCopy.add(node);
            }
        }
        for (ProtoNode item : itemsCopy) {
            totalItems++;
            List<ProtoNode> itemElement = getFields(item.parseChildren(), SHELF_ITEM_ELEMENT_PATH);
            if (itemElement != null && isShortsElement(itemElement, 0)) {
                item.remove();
                removedItems++;
            }
        }
        if (removedItems == 0) {
            return null;
        }
        if (removedItems == totalItems) {
            return EMPTY_BYTE_ARRAY;
        }
        try {
            return ProtoNode.write(element);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean isShortsElement(@Nullable List<ProtoNode> element, int depth) {
        if (element == null || depth > MAX_SHALLOW_ELEMENT_DEPTH) {
            return false;
        }

        List<ProtoNode> uriFields = getFields(element, ELEMENT_URI_PATH[0], ELEMENT_URI_PATH[1],
                ELEMENT_URI_PATH[2], ELEMENT_URI_PATH[3]);
        ProtoNode uriNode = ProtoNode.field(uriFields, ELEMENT_URI_PATH[4]);
        if (uriNode != null && isShortsElementTemplate(uriNode.decodeText())) {
            return true;
        }

        List<ProtoNode> model = getFields(element, ELEMENT_MODEL_PATH);
        if (model != null) {
            if (ProtoNode.field(model, SHORTS_SHELF_MODEL_FIELD) != null
                    || ProtoNode.field(model, SHORTS_VIDEO_CELL_MODEL_FIELD) != null
                    || ProtoNode.field(model, SHORTS_PIVOT_ITEM_MODEL_FIELD) != null) {
                return true;
            }
            List<ProtoNode> viewModel = getFields(model, YOUTUBE_MODEL_FIELD, VIEW_MODEL_FIELD);
            if (viewModel != null && ProtoNode.field(viewModel, SHORTS_LOCKUP_VIEW_MODEL_FIELD) != null) {
                return true;
            }
        }

        for (ProtoNode node : element) {
            if (node.getFieldNumber() == ELEMENT_CHILDREN_FIELD
                    && isShortsElement(node.parseChildren(), depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isShortsElementTemplate(@Nullable String uri) {
        if (uri == null || uri.isEmpty()) {
            return false;
        }
        for (String template : SHORTS_ELEMENT_TEMPLATES) {
            if (uri.contains(template)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private static List<ProtoNode> getFields(@Nullable List<ProtoNode> message, int... path) {
        for (int fieldNumber : path) {
            ProtoNode field = ProtoNode.field(message, fieldNumber);
            message = field == null ? null : field.parseChildren();
        }
        return message;
    }
}
