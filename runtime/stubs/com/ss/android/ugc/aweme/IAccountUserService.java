/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package com.ss.android.ugc.aweme;

import com.ss.android.ugc.aweme.profile.model.User;

/** Clean compile-time stub matching TikTok IAccountUserService binary signatures. */
public interface IAccountUserService {
    User getCurUser();
    String getCurUserId();
    String getCurSecUserId();
}
