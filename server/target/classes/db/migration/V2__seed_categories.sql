-- V2: Seed default categories
INSERT INTO categories (name, icon, color, is_default, sort_order) VALUES
    ('Utilities',       '⚡', '#f97316', TRUE, 1),
    ('Grocery',         '🛒', '#22c55e', TRUE, 2),
    ('Food & Dining',   '🍽️', '#ef4444', TRUE, 3),
    ('Gas & Fuel',      '⛽', '#eab308', TRUE, 4),
    ('Services',        '🔧', '#8b5cf6', TRUE, 5),
    ('Healthcare',      '💊', '#06b6d4', TRUE, 6),
    ('Transportation',  '🚌', '#3b82f6', TRUE, 7),
    ('Shopping',        '👗', '#ec4899', TRUE, 8),
    ('Financial',       '💳', '#64748b', TRUE, 9),
    ('Income',          '📥', '#10b981', TRUE, 10),
    ('Uncategorized',   '❔', '#6b7280', TRUE, 11);
