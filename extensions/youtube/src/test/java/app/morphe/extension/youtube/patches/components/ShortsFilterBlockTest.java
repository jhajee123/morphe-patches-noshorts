/*
 * Copyright 2026 Morphe.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.google.protobuf.CodedOutputStream;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import app.morphe.extension.shared.innertube.BrowseResponseOuterClass.BrowseTab;
import app.morphe.extension.shared.innertube.BrowseResponseOuterClass.TabRenderer;
import app.morphe.extension.shared.innertube.GuideResponseOuterClass.BrowseEndpoint;
import app.morphe.extension.shared.innertube.GuideResponseOuterClass.NavigationEndpoint;
import app.morphe.extension.shared.innertube.GuideResponseOuterClass.ReelWatchEndpoint;
import app.morphe.extension.youtube.innertube.ElementTexts.ComponentType;
import app.morphe.extension.youtube.innertube.ElementTexts.Element;
import app.morphe.extension.youtube.innertube.ElementTexts.ElementContainer;
import app.morphe.extension.youtube.innertube.ElementTexts.ElementHolder;
import app.morphe.extension.youtube.innertube.ElementTexts.ElementModel;
import app.morphe.extension.youtube.innertube.ElementTexts.ElementType;
import app.morphe.extension.youtube.innertube.ElementTexts.HorizontalShelfData;
import app.morphe.extension.youtube.innertube.ElementTexts.HorizontalShelfItem;
import app.morphe.extension.youtube.innertube.ElementTexts.HorizontalShelfModel;
import app.morphe.extension.youtube.innertube.ElementTexts.HorizontalShelfVideo;
import app.morphe.extension.youtube.innertube.ElementTexts.ShortsLockupViewModel;
import app.morphe.extension.youtube.innertube.ElementTexts.ShortsVideoCellModel;
import app.morphe.extension.youtube.innertube.ElementTexts.VideoData;
import app.morphe.extension.youtube.innertube.ElementTexts.VideoMetadata;
import app.morphe.extension.youtube.innertube.ElementTexts.ViewModelHolder;
import app.morphe.extension.youtube.innertube.ElementTexts.YoutubeModel;

public class ShortsFilterBlockTest {

    @Test
    public void tabTitleMatchingAvoidsFalsePositives() {
        assertTrue(ShortsBlocker.isShortsTabTitle("Shorts"));
        assertTrue(ShortsBlocker.isShortsTabTitle("  shorts "));
        assertTrue(ShortsBlocker.isShortsTabTitle("SHORTS"));

        assertFalse(ShortsBlocker.isShortsTabTitle("Videos"));
        assertFalse(ShortsBlocker.isShortsTabTitle("Playlists"));
        assertFalse(ShortsBlocker.isShortsTabTitle("Shorts Channel"));
        assertFalse(ShortsBlocker.isShortsTabTitle(null));
    }

    @Test
    public void canonicalUrlMatchingAvoidsFalsePositives() {
        assertTrue(ShortsBlocker.isShortsCanonicalUrl("/@creator/shorts"));
        assertTrue(ShortsBlocker.isShortsCanonicalUrl("/channel/UC123456/shorts/"));
        assertTrue(ShortsBlocker.isShortsCanonicalUrl("/@creator/shorts?si=abc"));
        assertTrue(ShortsBlocker.isShortsCanonicalUrl("/shorts"));

        assertFalse(ShortsBlocker.isShortsCanonicalUrl("/@coolshorts"));
        assertFalse(ShortsBlocker.isShortsCanonicalUrl("/@creator/videos"));
        assertFalse(ShortsBlocker.isShortsCanonicalUrl("/@creator/shorts-archive"));
        assertFalse(ShortsBlocker.isShortsCanonicalUrl(""));
    }

    @Test
    public void browseParamsMatchingWorksForRealYouTubeParams() {
        assertTrue(ShortsBlocker.isShortsBrowseParams("EgZzaG9ydHPyBgUKA5oBAA%3D%3D"));
        assertTrue(ShortsBlocker.isShortsBrowseParams("EgZzaG9ydHPyBgUKA5oBAA=="));

        assertFalse(ShortsBlocker.isShortsBrowseParams("EgZ2aWRlb3PyBgQKAjoA"));
        assertFalse(ShortsBlocker.isShortsBrowseParams("not-valid-base64!!!"));
        assertFalse(ShortsBlocker.isShortsBrowseParams(""));
    }

    @Test
    public void filterBrowseTabsRemovesShortsTabIncludingLocalizedAndSelected() throws Exception {
        BrowseTab homeTab = BrowseTab.newBuilder()
                .setTabRenderer(TabRenderer.newBuilder()
                        .setTitle("Home")
                        .setTabIdentifier("FEwhat_to_watch")
                        .setEndpoint(NavigationEndpoint.newBuilder()
                                .setBrowseEndpoint(BrowseEndpoint.newBuilder()
                                        .setBrowseId("FEwhat_to_watch"))))
                .build();

        BrowseTab englishShortsTab = BrowseTab.newBuilder()
                .setTabRenderer(TabRenderer.newBuilder()
                        .setTitle("Shorts")
                        .setTabIdentifier("FEshorts")
                        .setSelected(true)
                        .setEndpoint(NavigationEndpoint.newBuilder()
                                .setBrowseEndpoint(BrowseEndpoint.newBuilder()
                                        .setBrowseId("FEshorts"))))
                .build();

        BrowseTab localizedChannelShortsTab = BrowseTab.newBuilder()
                .setTabRenderer(TabRenderer.newBuilder()
                        .setTitle("Cortos")
                        .setEndpoint(NavigationEndpoint.newBuilder()
                                .setBrowseEndpoint(BrowseEndpoint.newBuilder()
                                        .setBrowseId("UC123456")
                                        .setParams("EgZzaG9ydHPyBgUKA5oBAA%3D%3D")
                                        .setCanonicalBaseUrl("/@creator/shorts"))))
                .build();

        BrowseTab videosTab = BrowseTab.newBuilder()
                .setTabRenderer(TabRenderer.newBuilder()
                        .setTitle("Videos")
                        .setEndpoint(NavigationEndpoint.newBuilder()
                                .setBrowseEndpoint(BrowseEndpoint.newBuilder()
                                        .setBrowseId("UC123456")
                                        .setParams("EgZ2aWRlb3PyBgQKAjoA")
                                        .setCanonicalBaseUrl("/@creator/videos"))))
                .build();

        List<Object> filtered = ShortsBlocker.filterBrowseTabs(
                List.of(homeTab, englishShortsTab, localizedChannelShortsTab, videosTab));
        assertEquals(2, filtered.size());
        assertSame(homeTab, filtered.get(0));
        assertSame(videosTab, filtered.get(1));

        // Never return an empty list if Shorts was the only tab.
        List<Object> single = List.of(englishShortsTab);
        assertSame(single, ShortsBlocker.filterBrowseTabs(single));
    }

    @Test
    public void commandBlockingCatchesDirectWrappedAndBrowseShortsCommands() throws IOException {
        byte[] directReel = NavigationEndpoint.newBuilder()
                .setReelWatchEndpoint(ReelWatchEndpoint.newBuilder().setIdentifier("abc"))
                .build().toByteArray();
        assertTrue(ShortsBlocker.isShortsCommandBytes(directReel));

        byte[] wrappedReel = wrapCommand(directReel);
        assertTrue(ShortsBlocker.isShortsCommandBytes(wrappedReel));

        byte[] shortsFeed = NavigationEndpoint.newBuilder()
                .setBrowseEndpoint(BrowseEndpoint.newBuilder().setBrowseId("FEshorts"))
                .build().toByteArray();
        assertTrue(ShortsBlocker.isShortsCommandBytes(shortsFeed));

        byte[] channelShorts = NavigationEndpoint.newBuilder()
                .setBrowseEndpoint(BrowseEndpoint.newBuilder()
                        .setBrowseId("UC123")
                        .setCanonicalBaseUrl("/@creator/shorts"))
                .build().toByteArray();
        assertTrue(ShortsBlocker.isShortsCommandBytes(channelShorts));

        byte[] channelHome = NavigationEndpoint.newBuilder()
                .setBrowseEndpoint(BrowseEndpoint.newBuilder()
                        .setBrowseId("UC123")
                        .setCanonicalBaseUrl("/@creator"))
                .build().toByteArray();
        assertFalse(ShortsBlocker.isShortsCommandBytes(channelHome));
        assertFalse(ShortsBlocker.isShortsCommandBytes(new byte[0]));
    }

    @Test
    public void elementFilterRemovesPureShortsAndStripsMixedShelfShorts() throws Exception {
        byte[] shortsCell = buildElementWithTemplate("shorts_video_cell.e",
                ElementModel.newBuilder()
                        .setShortsVideoCellModel(ShortsVideoCellModel.newBuilder()
                                .setData(ShortsLockupViewModel.getDefaultInstance()))
                        .build());
        assertEquals(0, ShortsBlocker.filterShortsElementBytes(shortsCell).length);

        byte[] lockupWithShortsModel = buildElementWithTemplate("lockup.e",
                ElementModel.newBuilder()
                        .setYoutubeModel(YoutubeModel.newBuilder()
                                .setViewModel(ViewModelHolder.newBuilder()
                                        .setShortsLockupViewModel(ShortsLockupViewModel.getDefaultInstance())))
                        .build());
        assertEquals(0, ShortsBlocker.filterShortsElementBytes(lockupWithShortsModel).length);

        byte[] regularVideo = buildElementWithTemplate("video_lockup_with_attachment.e",
                ElementModel.getDefaultInstance());
        assertSame(regularVideo, ShortsBlocker.filterShortsElementBytes(regularVideo));

        byte[] mixedShelf = buildElementWithTemplate("horizontal_shelf.e",
                ElementModel.newBuilder()
                        .setHorizontalShelfModel(HorizontalShelfModel.newBuilder()
                                .setData(HorizontalShelfData.newBuilder()
                                        .addItems(HorizontalShelfItem.newBuilder()
                                                .setVideo(HorizontalShelfVideo.newBuilder()
                                                        .setVideoData(VideoData.newBuilder()
                                                                .setMetadata(VideoMetadata.newBuilder()
                                                                        .setTitle("Regular Video")))))
                                        .addItems(HorizontalShelfItem.newBuilder()
                                                .setElementContainer(ElementContainer.newBuilder()
                                                        .setElementHolder(ElementHolder.newBuilder()
                                                                .setElement(Element.newBuilder()
                                                                        .setType(ElementType.newBuilder()
                                                                                .setComponentType(ComponentType.newBuilder()
                                                                                        .setModel(ElementModel.newBuilder()
                                                                                                .setYoutubeModel(YoutubeModel.newBuilder()
                                                                                                        .setViewModel(ViewModelHolder.newBuilder()
                                                                                                                .setShortsLockupViewModel(ShortsLockupViewModel.getDefaultInstance()))))))))))))
                        .build());

        byte[] strippedMixed = ShortsBlocker.filterShortsElementBytes(mixedShelf);
        assertTrue(strippedMixed.length > 0 && strippedMixed.length < mixedShelf.length);
        Element parsedMixed = Element.parseFrom(strippedMixed);
        assertEquals(1, parsedMixed.getType().getComponentType().getModel()
                .getHorizontalShelfModel().getData().getItemsCount());
        assertEquals("Regular Video", parsedMixed.getType().getComponentType().getModel()
                .getHorizontalShelfModel().getData().getItems(0)
                .getVideo().getVideoData().getMetadata().getTitle());

        byte[] shortsOnlyShelf = buildElementWithTemplate("horizontal_shelf.e",
                ElementModel.newBuilder()
                        .setHorizontalShelfModel(HorizontalShelfModel.newBuilder()
                                .setData(HorizontalShelfData.newBuilder()
                                        .addItems(HorizontalShelfItem.newBuilder()
                                                .setElementContainer(ElementContainer.newBuilder()
                                                        .setElementHolder(ElementHolder.newBuilder()
                                                                .setElement(Element.newBuilder()
                                                                        .setType(ElementType.newBuilder()
                                                                                .setComponentType(ComponentType.newBuilder()
                                                                                        .setModel(ElementModel.newBuilder()
                                                                                                .setShortsVideoCellModel(ShortsVideoCellModel.getDefaultInstance()))))))))))
                        .build());
        assertEquals(0, ShortsBlocker.filterShortsElementBytes(shortsOnlyShelf).length);
    }

    private static byte[] wrapCommand(byte[] innerCommand) throws IOException {
        ByteArrayOutputStream innerOut = new ByteArrayOutputStream();
        CodedOutputStream innerCos = CodedOutputStream.newInstance(innerOut);
        innerCos.writeByteArray(1, innerCommand);
        innerCos.flush();

        ByteArrayOutputStream outerOut = new ByteArrayOutputStream();
        CodedOutputStream outerCos = CodedOutputStream.newInstance(outerOut);
        outerCos.writeByteArray(200453700, innerOut.toByteArray());
        outerCos.flush();
        return outerOut.toByteArray();
    }

    private static byte[] buildElementWithTemplate(String uri, ElementModel model) throws IOException {
        ByteArrayOutputStream uriConfig = new ByteArrayOutputStream();
        CodedOutputStream uriCos = CodedOutputStream.newInstance(uriConfig);
        uriCos.writeString(1, uri);
        uriCos.flush();

        ByteArrayOutputStream templateConfig = new ByteArrayOutputStream();
        CodedOutputStream tplCos = CodedOutputStream.newInstance(templateConfig);
        tplCos.writeByteArray(172035250, uriConfig.toByteArray());
        tplCos.flush();

        ByteArrayOutputStream componentType = new ByteArrayOutputStream();
        CodedOutputStream ctCos = CodedOutputStream.newInstance(componentType);
        ctCos.writeByteArray(3, templateConfig.toByteArray());
        ctCos.writeByteArray(5, model.toByteArray());
        ctCos.flush();

        ByteArrayOutputStream elementType = new ByteArrayOutputStream();
        CodedOutputStream etCos = CodedOutputStream.newInstance(elementType);
        etCos.writeByteArray(168777401, componentType.toByteArray());
        etCos.flush();

        ByteArrayOutputStream element = new ByteArrayOutputStream();
        CodedOutputStream elCos = CodedOutputStream.newInstance(element);
        elCos.writeByteArray(1, elementType.toByteArray());
        elCos.flush();

        return element.toByteArray();
    }
}
