package com.letraaletra.api.features.shop.infrastructure.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.letraaletra.api.features.shop.application.port.ShopPurchasePort;
import com.letraaletra.api.features.shop.application.port.ShopPurchaseResult;
import com.letraaletra.api.infrastructure.persistence.ProcedureExceptionTranslator;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Port Quarkus (opcao B, Fase 4) de {@code ShopPurchaseAdapter} (Spring/JdbcTemplate).
 * Chama {@code sp_buy_offer} via JDBC Agroal e traduz erros por
 * {@link ProcedureExceptionTranslator}.
 */
@ApplicationScoped
public class ShopPurchaseAdapter implements ShopPurchasePort {

    private final DataSource dataSource;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Inject
    public ShopPurchaseAdapter(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public ShopPurchaseResult purchase(UUID userId, UUID offerId) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT sp_buy_offer(?, ?)")) {
            ps.setObject(1, userId);
            ps.setObject(2, offerId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalStateException("sp_buy_offer returned no result");
                }
                String json = rs.getString(1);
                return parse(json);
            }
        } catch (SQLException ex) {
            throw ProcedureExceptionTranslator.translateGeneric(ex);
        }
    }

    private ShopPurchaseResult parse(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            List<UUID> transactionIds = new ArrayList<>();
            JsonNode ids = root.get("transaction_ids");
            if (ids != null && ids.isArray()) {
                for (JsonNode id : ids) {
                    transactionIds.add(UUID.fromString(id.asText()));
                }
            }
            long newSoftCoins = root.has("new_soft_coins") ? root.get("new_soft_coins").asLong() : 0L;
            long newHardGems = root.has("new_hard_gems") ? root.get("new_hard_gems").asLong() : 0L;
            return new ShopPurchaseResult(List.copyOf(transactionIds), newSoftCoins, newHardGems);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to parse sp_buy_offer result", ex);
        }
    }
}
