package io.jcachedb.core.eviction;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Manual O(1) Least Recently Used (LRU) eviction policy built from scratch
 * using a {@link HashMap} and a custom doubly linked list with sentinel nodes.
 *
 * <p>Most recently used keys sit near {@code head}; the least recently used victim
 * sits at {@code tail.prev}.
 */
public final class LRUEvictionPolicy implements EvictionPolicy {

    private static final class Node {
        final String key;
        Node prev;
        Node next;

        Node(String key) {
            this.key = key;
        }
    }

    private final Map<String, Node> index = new HashMap<>();
    private final Node head = new Node(null);
    private final Node tail = new Node(null);
    private final ReentrantLock lock = new ReentrantLock();

    public LRUEvictionPolicy() {
        head.next = tail;
        tail.prev = head;
    }

    @Override
    public String name() {
        return "LRU";
    }

    @Override
    public void onInsert(String key, long expiresAtMillis) {
        lock.lock();
        try {
            Node existing = index.get(key);
            if (existing != null) {
                moveToFront(existing);
                return;
            }
            Node node = new Node(key);
            index.put(key, node);
            addToFront(node);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void onAccess(String key) {
        lock.lock();
        try {
            Node node = index.get(key);
            if (node != null) {
                moveToFront(node);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void onRemove(String key) {
        lock.lock();
        try {
            Node node = index.remove(key);
            if (node != null) {
                unlink(node);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public Optional<String> selectVictim() {
        lock.lock();
        try {
            Node lru = tail.prev;
            return lru == head ? Optional.empty() : Optional.of(lru.key);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void clear() {
        lock.lock();
        try {
            index.clear();
            head.next = tail;
            tail.prev = head;
        } finally {
            lock.unlock();
        }
    }

    private void addToFront(Node node) {
        node.next = head.next;
        node.prev = head;
        head.next.prev = node;
        head.next = node;
    }

    private void unlink(Node node) {
        node.prev.next = node.next;
        node.next.prev = node.prev;
        node.prev = null;
        node.next = null;
    }

    private void moveToFront(Node node) {
        unlink(node);
        addToFront(node);
    }
}
