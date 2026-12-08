/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package com.ss.android.ugc.aweme.feed.model;

import java.util.List;

/** Compile-time stub matching TikTok FeedItemList binary signatures. */
public class FeedItemList {
    public List<Aweme> items;
    public String dataUserId;
    public boolean hasLocateItem;
    public int hasMoreUp;
    public long maxCursor;
    public long minCursor;
    public int loadLatestInsertCount;
    public int placeHolderRemovedCount;

    public List<Aweme> getItems() { return items; }
    public void setItems(List<Aweme> items) { this.items = items; }
}
