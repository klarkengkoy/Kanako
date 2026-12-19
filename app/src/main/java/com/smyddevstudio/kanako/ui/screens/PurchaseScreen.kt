package com.smyddevstudio.kanako.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.smyddevstudio.kanako.ui.theme.KanakoUiProfile
import com.smyddevstudio.kanako.ui.theme.LocalKanakoMotionEnabled
import com.smyddevstudio.kanako.R
import com.smyddevstudio.kanako.data.account.AccountState
import com.smyddevstudio.kanako.data.account.AccountIssue
import com.smyddevstudio.kanako.data.billing.BillingIssue
import com.smyddevstudio.kanako.data.billing.BillingState
import com.smyddevstudio.kanako.data.billing.PurchasePlan
import com.smyddevstudio.kanako.data.billing.TRIAL_OFFER_DAYS
import com.smyddevstudio.kanako.ui.components.KanakoButton
import com.smyddevstudio.kanako.ui.components.KanakoOutlinedButton
import com.smyddevstudio.kanako.ui.components.KanakoTextButton

@Composable
internal fun PurchaseScreen(
    billing: BillingState,
    onPurchase: (PurchasePlan) -> Unit,
    onRestore: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    account: AccountState? = null,
    preferTrialFirst: Boolean = false,
    onStartTrial: () -> Unit = {},
    onContinueTrial: () -> Unit = {}
) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val trial = account?.grant
        val trialActive = account?.canRead == true && !account.hasPaidAccess && !account.testSession
        val trialEnded = trial != null && !trial.trialAvailable && !trialActive
        val trialFirst = preferTrialFirst && trial?.trialAvailable == true
        var showPlans by rememberSaveable(trialFirst) { mutableStateOf(!trialFirst) }
        val duration = if (LocalKanakoMotionEnabled.current) KanakoUiProfile.expandDuration else 0
        if (trialEnded) {
            Text(
                stringResource(R.string.purchase_trial_ended),
                style = MaterialTheme.typography.headlineMedium
            )
        }
        Text(
            if (trialFirst) stringResource(R.string.purchase_trial_title, TRIAL_OFFER_DAYS)
            else stringResource(R.string.purchase_title),
            style = if (trialFirst) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() }
        )
        if (trial?.trialAvailable == true) {
            Text(
                stringResource(R.string.purchase_trial_offer, TRIAL_OFFER_DAYS),
                style = MaterialTheme.typography.bodyLarge
            )
            KanakoButton(
                onClick = onStartTrial,
                enabled = !account.busy && !billing.purchasing && !(billing.showFeedback && billing.verifying),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) { Text(stringResource(R.string.purchase_start_trial, TRIAL_OFFER_DAYS)) }
        } else if (trialActive && trial != null) {
            Text(stringResource(R.string.purchase_trial_active, formatAccessDeadline(trial.trialEndsAtMillis)),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            KanakoButton(onClick = onContinueTrial, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.purchase_continue_trial))
            }
        }
        if (trialFirst) {
            KanakoTextButton(
                onClick = { showPlans = !showPlans },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    stringResource(if (showPlans) R.string.purchase_hide_plans else R.string.purchase_see_plans),
                    fontWeight = FontWeight.Bold
                )
            }
        }
        AnimatedVisibility(
            visible = showPlans,
            enter = expandVertically(tween(duration)) + fadeIn(tween(duration)),
            exit = shrinkVertically(tween(duration)) + fadeOut(tween(duration))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PurchasePlan.entries.forEach { plan ->
                    val offer = billing.offers.singleOrNull { it.plan == plan }
                    KanakoOutlinedButton(
                        onClick = { onPurchase(plan) },
                        enabled = offer != null && account?.canPurchase != false && account?.busy != true && !billing.refreshing && !billing.purchasing && !billing.verifying &&
                            !billing.pendingPurchase && billing.issue != BillingIssue.VERIFICATION,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
                    ) {
                        Column(
                            Modifier.padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(stringResource(when (plan) {
                                PurchasePlan.MONTHLY -> R.string.purchase_monthly
                                PurchasePlan.YEARLY -> R.string.purchase_yearly
                                PurchasePlan.LIFETIME -> R.string.purchase_lifetime
                            }), style = MaterialTheme.typography.titleMedium)
                            if (offer == null) Text(stringResource(R.string.purchase_option_unavailable))
                            else Text(stringResource(when (plan) {
                                PurchasePlan.MONTHLY -> R.string.purchase_monthly_price
                                PurchasePlan.YEARLY -> R.string.purchase_yearly_price
                                PurchasePlan.LIFETIME -> R.string.purchase_lifetime_price
                            }, offer.formattedPrice))
                            Text(
                                stringResource(when (plan) {
                                    PurchasePlan.MONTHLY -> R.string.purchase_monthly_description
                                    PurchasePlan.YEARLY -> R.string.purchase_yearly_description
                                    PurchasePlan.LIFETIME -> R.string.purchase_lifetime_terms
                                }),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                Text(stringResource(R.string.purchase_subscriptions_terms), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val checking = billing.showFeedback && (billing.refreshing || billing.purchasing || billing.verifying)
            val issue = billing.issue?.takeUnless { billing.verifying || !billing.showFeedback }
            val message = when {
                checking && billing.verifying -> R.string.purchase_verifying
                checking -> R.string.purchase_loading
                else -> when (issue) {
                    BillingIssue.UNAVAILABLE, BillingIssue.CONNECTION -> R.string.purchase_unavailable
                    BillingIssue.PRODUCTS -> R.string.purchase_products_unavailable
                    BillingIssue.PURCHASE -> R.string.purchase_failed
                    BillingIssue.VERIFICATION -> R.string.purchase_verification_failed
                    BillingIssue.ACKNOWLEDGEMENT -> R.string.purchase_acknowledgement_failed
                    BillingIssue.NO_PURCHASES -> R.string.purchase_none_found
                    null -> null
                }
            }
            Box(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
                // Reserve room for the no-purchase result while Google Play is being checked.
                if (message != R.string.purchase_none_found) {
                    Text(
                        stringResource(R.string.purchase_none_found),
                        modifier = Modifier.alpha(0f).clearAndSetSemantics {},
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (message != null) {
                    Text(stringResource(message), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (checking || account?.busy == true) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Spacer(Modifier.height(4.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                KanakoTextButton(
                    onClick = onRestore,
                    modifier = Modifier.weight(1f, fill = false),
                    enabled = !billing.refreshing && !billing.purchasing && !billing.verifying
                ) {
                    Text(stringResource(R.string.purchase_restore), textAlign = TextAlign.Center)
                }
                KanakoTextButton(onClick = onClose, modifier = Modifier.weight(1f, fill = false)) {
                    Text(stringResource(R.string.purchase_close), textAlign = TextAlign.Center)
                }
            }
            if (billing.pendingPurchase) {
                Text(stringResource(R.string.purchase_pending),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (!checking && issue != null && issue != BillingIssue.NO_PURCHASES) {
                KanakoTextButton(onClick = onRetry, enabled = !billing.refreshing && !billing.purchasing && !billing.verifying) {
                    Text(stringResource(R.string.purchase_retry))
                }
            }
            if (account?.issue != null) {
                Text(stringResource(if (account.issue == AccountIssue.TRIAL)
                    R.string.purchase_trial_failed else R.string.account_connection_failed),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@androidx.compose.ui.tooling.preview.Preview(name = "Compact large text", widthDp = 320, heightDp = 640, fontScale = 2f)
@androidx.compose.ui.tooling.preview.Preview(name = "Japanese", locale = "ja")
@Composable
private fun PurchaseChoicePreview() {
    com.smyddevstudio.kanako.ui.theme.KanakoTheme {
        PurchaseScreen(
            billing = BillingState(purchasesResolved = true),
            account = AccountState(
                configured = true, userId = "preview", accessServiceConfigured = true,
                grant = com.smyddevstudio.kanako.data.account.AccountGrant(
                    "preview", 1_800_000_000_000L, 0, 0,
                    com.smyddevstudio.kanako.data.billing.PaidAccess.None,
                    86_400_000, 0, checkoutAllowed = true
                )
            ),
            onPurchase = {}, onRestore = {}, onRetry = {},
            onClose = {}
        )
    }
}
