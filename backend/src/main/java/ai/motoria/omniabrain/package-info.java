/**
 * Integration with OmniaBrain, the group's management platform (add-integracion-omniabrain): system of record of
 * customers, contracts, electronic invoicing, collection, settlements and claim tickets. Motoria keeps only references
 * and the state it needs to operate (design D1).
 * <ul>
 *   <li>{@link ai.motoria.omniabrain.integration.OmniaBrainPort}: the operations, implemented by
 *       {@link ai.motoria.omniabrain.service.OmniaBrainService} on top of the transactional outbox;</li>
 *   <li>adapters ({@code motoria.omniabrain.adapter}): {@code manual} (default, nothing leaves Motoria; events stay for
 *       manual loading and an operator records payments and contracts), {@code http} (generic signed JSON, mapped to
 *       OmniaBrain's API once its documentation arrives) and {@code simulator} (demo);</li>
 *   <li>inbound webhook {@code POST /integrations/omniabrain/webhook}: HMAC-SHA256 signature, time window,
 *       idempotency, state-machine validation and log.</li>
 * </ul>
 * With {@code motoria.omniabrain.enabled=false} (default) nothing changes in the rest of Motoria.
 */
package ai.motoria.omniabrain;
