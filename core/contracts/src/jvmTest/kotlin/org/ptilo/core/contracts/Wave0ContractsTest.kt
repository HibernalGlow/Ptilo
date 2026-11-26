package org.ptilo.core.contracts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Wave0ContractsTest {

    @Test
    fun illustCommentDtoRemainsBackwardCompatibleAndSupportsRepliesAndStamps() {
        val legacyJson = """
            {
              "id": 100,
              "comment": "nice",
              "date": "2026-11-26T12:00:00+09:00",
              "userId": 42,
              "userName": "Alice"
            }
        """.trimIndent()
        val decodedLegacy = PtiloJson.instance.decodeFromString(IllustCommentDto.serializer(), legacyJson)
        assertEquals(100L, decodedLegacy.id)
        assertEquals("", decodedLegacy.userAvatarUrl)
        assertNull(decodedLegacy.parentCommentId)
        assertFalse(decodedLegacy.hasReplies)
        assertEquals(0, decodedLegacy.replyCount)
        assertNull(decodedLegacy.stampId)
        assertNull(decodedLegacy.stampUrl)

        val rich = IllustCommentDto(
            id = 200L,
            comment = "",
            date = "2026-11-26T12:05:00+09:00",
            userId = 43L,
            userName = "Bob",
            parentCommentId = 100L,
            hasReplies = true,
            replyCount = 3,
            stampId = 301L,
            stampUrl = "https://s.pximg.net/stamp/301.png"
        )
        val encoded = PtiloJson.instance.encodeToString(IllustCommentDto.serializer(), rich)
        val decodedRich = PtiloJson.instance.decodeFromString(IllustCommentDto.serializer(), encoded)
        assertEquals(rich, decodedRich)
    }

    @Test
    fun discoverAndRankingContractsRoundTrip() {
        val detail = PixivisionArticleDetailDto(
            id = 9001L,
            title = "Winter Showcase",
            category = "illustration",
            works = listOf(
                PixivisionArticleWorkDto(
                    workId = 123456L,
                    title = "Snowfall",
                    authorId = 789L,
                    authorName = "Kuro"
                )
            )
        )
        val tag = UserWorkTagDto(tag = "オリジナル", translatedName = "原创", count = 42)
        val liker = IllustLikerDto(userId = 7L, userName = "Tester", isFollowed = true)

        assertEquals("原创", tag.displayName)
        assertEquals("no_trans", UserWorkTagDto(tag = "no_trans").displayName)
        assertEquals(
            detail,
            PtiloJson.instance.decodeFromString(
                PixivisionArticleDetailDto.serializer(),
                PtiloJson.instance.encodeToString(PixivisionArticleDetailDto.serializer(), detail)
            )
        )
        assertEquals(
            liker,
            PtiloJson.instance.decodeFromString(
                IllustLikerDto.serializer(),
                PtiloJson.instance.encodeToString(IllustLikerDto.serializer(), liker)
            )
        )
        assertEquals(RankingEndpointKind.PIXIV_OFFICIAL, RankingEndpointKind.valueOf("PIXIV_OFFICIAL"))
        assertEquals(DiscoverRouteKind.SHAFT_RANK_ENDPOINT, DiscoverRouteKind.valueOf("SHAFT_RANK_ENDPOINT"))
    }

    @Test
    fun watchlistReportUgoiraSnapshotAndDownloadContractsRoundTrip() {
        val report = ReportSubmitResultDto(ReportTargetType.NOVEL, 55L, 3, accepted = true)
        val commentPage = CommentPageDto(
            comments = listOf(IllustCommentDto(1L, "hello", "", 2L, "U", hasReplies = true, replyCount = 1)),
            replyBranches = listOf(
                CommentReplyBranchDto(
                    parentCommentId = 1L,
                    replies = listOf(IllustCommentDto(2L, "reply", "", 3L, "V", parentCommentId = 1L)),
                    loaded = true
                )
            )
        )
        val clipSpec = UgoiraClipSpecDto(
            illustId = 88L,
            range = UgoiraClipRangeDto(2, 9, 20),
            format = UgoiraClipExportFormat.MP4,
            speedMultiplier = 1.5f
        )
        val bundle = SnapshotManifestBundleDto(
            snapshotId = "snap-1",
            illustId = 88L,
            includeComments = true,
            originalCoverage = SnapshotOriginalCoverageDto.ALL,
            comments = SnapshotCommentCacheDto(illustId = 88L),
            hasUgoiraFrames = true
        )
        val policy = DownloadPolicyDto(
            bucket = DownloadBucketKind.SERIES,
            template = "{series_title}/{title}",
            storageChoice = StorageChoiceKind.LOCAL_DIRECTORY,
            overwritePolicy = OverwritePolicyKind.RENAME
        )
        val mergeOpts = SeriesMergeExportOptionsDto(
            seriesId = 99L,
            format = NovelExportFormatKind.EPUB,
            epubOptions = EpubExportOptionsDto(imageRetryMode = EpubImageRetryModeDto.BATCH)
        )

        assertEquals(
            report,
            PtiloJson.instance.decodeFromString(
                ReportSubmitResultDto.serializer(),
                PtiloJson.instance.encodeToString(ReportSubmitResultDto.serializer(), report)
            )
        )
        assertEquals(
            commentPage,
            PtiloJson.instance.decodeFromString(
                CommentPageDto.serializer(),
                PtiloJson.instance.encodeToString(CommentPageDto.serializer(), commentPage)
            )
        )
        assertEquals(
            clipSpec,
            PtiloJson.instance.decodeFromString(
                UgoiraClipSpecDto.serializer(),
                PtiloJson.instance.encodeToString(UgoiraClipSpecDto.serializer(), clipSpec)
            )
        )
        assertEquals(
            bundle,
            PtiloJson.instance.decodeFromString(
                SnapshotManifestBundleDto.serializer(),
                PtiloJson.instance.encodeToString(SnapshotManifestBundleDto.serializer(), bundle)
            )
        )
        assertEquals(
            policy,
            PtiloJson.instance.decodeFromString(
                DownloadPolicyDto.serializer(),
                PtiloJson.instance.encodeToString(DownloadPolicyDto.serializer(), policy)
            )
        )
        assertEquals(
            mergeOpts,
            PtiloJson.instance.decodeFromString(
                SeriesMergeExportOptionsDto.serializer(),
                PtiloJson.instance.encodeToString(SeriesMergeExportOptionsDto.serializer(), mergeOpts)
            )
        )
    }

    @Test
    fun communityAndFanboxContractsRoundTrip() {
        val artlistPage = ArtlistPageDto(
            items = listOf(ArtlistDto(id = 1L, uid = 2L, name = "Favorites", workCount = 12, saved = true)),
            nextBefore = 10L
        )
        val synonymGroup = SynonymGroupDto(
            target = SynonymTargetDto(id = 1L, name = "EVA"),
            synonyms = listOf(SynonymTagDto(id = 2L, targetId = 1L, name = "エヴァ", remark = "EVA"))
        )
        val plan = RequestPlanDetailDto(
            plan = RequestPlanDto(id = 3L, standardPrice = 5000, titleOriginal = "Icon", titleTranslation = "头像约稿")
        )
        val fanboxPost = FanboxPostDto(
            id = "p1",
            title = "WIP",
            creatorId = "creator",
            blocks = listOf(FanboxPostBodyBlockDto(type = "p", text = "hello"))
        )
        val plazaPost = PlazaPostDto(id = 9L, uid = 10L, displayName = "Mia", text = "hi")
        val chatRoom = ChatRoomDto(roomId = "global", kind = "global")
        val chatMessage = ChatMessageDto(id = 1L, roomId = "global", uid = 10L, text = "yo")
        val backupStatus = AccountBackupStatusDto(uid = 10L, bound = true, emailMasked = "a***@b.com")

        assertTrue(plan.plan.displayTitle == "头像约稿")
        assertEquals(
            artlistPage,
            PtiloJson.instance.decodeFromString(
                ArtlistPageDto.serializer(),
                PtiloJson.instance.encodeToString(ArtlistPageDto.serializer(), artlistPage)
            )
        )
        assertEquals(
            synonymGroup,
            PtiloJson.instance.decodeFromString(
                SynonymGroupDto.serializer(),
                PtiloJson.instance.encodeToString(SynonymGroupDto.serializer(), synonymGroup)
            )
        )
        assertEquals(
            fanboxPost,
            PtiloJson.instance.decodeFromString(
                FanboxPostDto.serializer(),
                PtiloJson.instance.encodeToString(FanboxPostDto.serializer(), fanboxPost)
            )
        )
        assertEquals(
            plazaPost,
            PtiloJson.instance.decodeFromString(
                PlazaPostDto.serializer(),
                PtiloJson.instance.encodeToString(PlazaPostDto.serializer(), plazaPost)
            )
        )
        assertEquals(
            chatRoom,
            PtiloJson.instance.decodeFromString(
                ChatRoomDto.serializer(),
                PtiloJson.instance.encodeToString(ChatRoomDto.serializer(), chatRoom)
            )
        )
        assertEquals(
            chatMessage,
            PtiloJson.instance.decodeFromString(
                ChatMessageDto.serializer(),
                PtiloJson.instance.encodeToString(ChatMessageDto.serializer(), chatMessage)
            )
        )
        assertEquals(
            backupStatus,
            PtiloJson.instance.decodeFromString(
                AccountBackupStatusDto.serializer(),
                PtiloJson.instance.encodeToString(AccountBackupStatusDto.serializer(), backupStatus)
            )
        )
    }
}
