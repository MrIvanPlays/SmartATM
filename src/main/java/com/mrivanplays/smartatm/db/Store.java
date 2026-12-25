/*
 * Copyright (c) Ivan Pekov 2026
 * Copyright (c) Contributors 2026
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

package com.mrivanplays.smartatm.db;

import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.jdbc.JdbcConnectionSource;
import com.j256.ormlite.misc.TransactionManager;
import com.j256.ormlite.table.TableUtils;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * The banknotes in circulation and the bank cards. A banknote's serial can be redeemed once, which makes any
 * copies of it worthless.
 *
 * <p>All methods block, so don't call them from the main thread.
 */
public final class Store implements AutoCloseable {

    // no 0/o, 1/l/i, as serials are shown to players
    private static final String SERIAL_ALPHABET = "23456789abcdefghjkmnpqrstuvwxyz";
    private static final int SERIAL_LENGTH = 10;

    private final SecureRandom random = new SecureRandom();
    private final JdbcConnectionSource connectionSource;
    private final Dao<IssuedNote, String> notes;
    private final Dao<Card, UUID> cards;

    /** Owners of cards which weren't handed over yet, with the card to go back to if that doesn't happen */
    private final Map<UUID, Optional<Card>> undelivered = new ConcurrentHashMap<>();

    public Store(Path file) throws SQLException {
        this.connectionSource = new JdbcConnectionSource("jdbc:sqlite:" + file.toAbsolutePath());
        TableUtils.createTableIfNotExists(this.connectionSource, IssuedNote.class);
        TableUtils.createTableIfNotExists(this.connectionSource, Card.class);
        this.notes = DaoManager.createDao(this.connectionSource, IssuedNote.class);
        this.cards = DaoManager.createDao(this.connectionSource, Card.class);
    }

    public synchronized IssuedNote issue(long value) throws SQLException {
        String serial = this.random
                .ints(SERIAL_LENGTH, 0, SERIAL_ALPHABET.length())
                .mapToObj(i -> String.valueOf(SERIAL_ALPHABET.charAt(i)))
                .collect(Collectors.joining());
        IssuedNote note = new IssuedNote(serial, value);
        this.notes.create(note);
        return note;
    }

    /** Invalidates the serials. Returns the notes which were valid until now, each of them once. */
    public synchronized List<IssuedNote> redeem(List<String> serials) throws SQLException {
        return TransactionManager.callInTransaction(this.connectionSource, () -> {
            List<IssuedNote> redeemed = new ArrayList<>();
            for (String serial : serials) {
                IssuedNote note = this.notes.queryForId(serial);
                if (note != null) {
                    this.notes.delete(note);
                    redeemed.add(note);
                }
            }
            return redeemed;
        });
    }

    /** Makes redeemed notes valid again. */
    public synchronized void restore(List<IssuedNote> notes) throws SQLException {
        this.notes.create(notes);
    }

    public synchronized boolean hasCard(UUID owner) throws SQLException {
        return this.cards.idExists(owner);
    }

    /**
     * Creates a card, replacing the player's previous one. Returns its ID.
     *
     * <p>Has to be followed by either {@link #cardDelivered(UUID)} or {@link #cancelCard(UUID)}.
     */
    public synchronized String issueCard(UUID owner, String pin) throws SQLException {
        Card card = new Card(owner, pin);
        Optional<Card> previous = Optional.ofNullable(this.cards.queryForId(owner));
        this.cards.createOrUpdate(card);
        this.undelivered.put(owner, previous);
        return card.cardId;
    }

    /** Makes the issued card final. Doesn't block. */
    public void cardDelivered(UUID owner) {
        this.undelivered.remove(owner);
    }

    /** Takes back a card which wasn't delivered, making the player's previous one valid again. */
    public synchronized void cancelCard(UUID owner) throws SQLException {
        Optional<Card> previous = this.undelivered.remove(owner);
        if (previous == null) {
            return;
        }
        if (previous.isPresent()) {
            this.cards.update(previous.get());
        } else {
            this.cards.deleteById(owner);
        }
    }

    /** Blocks the player's card, no matter how many wrong PINs are allowed. Returns false if they have none. */
    public synchronized boolean blockCard(UUID owner) throws SQLException {
        Card card = this.cards.queryForId(owner);
        if (card == null) {
            return false;
        }
        card.failedAttempts = Integer.MAX_VALUE;
        this.cards.update(card);
        return true;
    }

    /**
     * @param user the only player who may use the card, or null if anyone may
     * @param maxWrongPins how many wrong PINs in a row block the card
     */
    public synchronized PinCheck checkPin(String cardId, String pin, UUID user, int maxWrongPins) throws SQLException {
        List<Card> found = this.cards.queryForFieldValuesArgs(Map.of("cardId", cardId));
        if (found.isEmpty()) {
            return new PinCheck(PinCheck.Status.INVALID_CARD, null);
        }
        Card card = found.getFirst();
        if (user != null && !user.equals(card.owner)) {
            return new PinCheck(PinCheck.Status.NOT_OWNER, null);
        }
        if (card.failedAttempts >= maxWrongPins) {
            return new PinCheck(PinCheck.Status.BLOCKED, null);
        }
        if (!card.matches(pin)) {
            card.failedAttempts++;
            this.cards.update(card);
            return new PinCheck(PinCheck.Status.WRONG_PIN, null);
        }
        if (card.failedAttempts > 0) {
            card.failedAttempts = 0;
            this.cards.update(card);
        }
        return new PinCheck(PinCheck.Status.CORRECT, card.owner);
    }

    @Override
    public synchronized void close() throws SQLException {
        for (UUID owner : this.undelivered.keySet()) {
            cancelCard(owner);
        }
        this.connectionSource.closeQuietly();
    }
}
