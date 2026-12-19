package com.handydev.financier.activity;

import android.content.ContentValues;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import androidx.test.core.app.ApplicationProvider;

import com.handydev.financier.R;
import com.handydev.financier.db.Database;
import com.handydev.financier.db.DatabaseAdapter;
import com.handydev.financier.db.DatabaseHelper;
import com.handydev.financier.db.DatabaseHelper_;
import com.handydev.financier.db.DatabaseHelper.TransactionAttributeColumns;
import com.handydev.financier.model.Account;
import com.handydev.financier.model.Attribute;
import com.handydev.financier.model.Category;
import com.handydev.financier.model.Currency;
import com.handydev.financier.model.MultiChoiceItem;
import com.handydev.financier.model.SystemAttribute;
import com.handydev.financier.model.Transaction;
import com.handydev.financier.model.TransactionAttribute;
import com.handydev.financier.test.AccountBuilder;
import com.handydev.financier.test.CategoryBuilder;
import com.handydev.financier.test.CurrencyBuilder;
import com.handydev.financier.view.NodeInflater;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Regression tests for GitHub Issue #19: editing a transaction whose category
 * has an unassigned list attribute must not crash with a NullPointerException.
 */
@RunWith(RobolectricTestRunner.class)
public class UnassignedCategoryAttributeTest {

    private DatabaseAdapter db;
    private Account account;

    @Before
    public void setUp() {
        android.content.Context context = ApplicationProvider.getApplicationContext();
        DatabaseHelper_.getInstance_(context).getWritableDatabase();
        db = new DatabaseAdapter(context);
        db.open();

        Currency currency = CurrencyBuilder.withDb(db)
                .name("USD")
                .title("US Dollar")
                .symbol("$")
                .makeDefault()
                .create();
        account = AccountBuilder.createDefault(db, currency);
    }

    @After
    public void tearDown() {
        if (db != null) {
            db.close();
        }
        DatabaseHelper helper = DatabaseHelper_.getInstance_(ApplicationProvider.getApplicationContext());
        if (helper != null) {
            helper.close();
        }
        ApplicationProvider.getApplicationContext().deleteDatabase(Database.DATABASE_NAME);
    }

    @Test
    public void editingTransactionWithUnassignedListAttribute_opensTransactionActivityWithoutCrash() {
        Attribute listAttr = createListAttribute("Payment Method", "Cash;Card;Transfer", null);
        Category category = createExpenseCategoryWithAttributes("Dining", Collections.singletonList(listAttr));

        ActivityController<TransactionActivity> createController = Robolectric.buildActivity(TransactionActivity.class).setup();
        TransactionActivity createActivity = createController.get();
        LinearLayout hostLayout = new LinearLayout(createActivity);
        CategorySelector<TransactionActivity> selector = buildSelectorWithAttributesLayout(createActivity, hostLayout);
        selector.selectCategory(category.id, false);
        selector.addAttributes(new Transaction());

        Transaction tx = new Transaction();
        tx.fromAccountId = account.id;
        tx.categoryId = category.id;
        tx.fromAmount = -2500;
        long savedTxId = db.insertOrUpdate(tx, selector.getAttributes());
        createController.pause().stop().destroy();

        Intent editIntent = new Intent(ApplicationProvider.getApplicationContext(), TransactionActivity.class);
        editIntent.putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, savedTxId);

        ActivityController<TransactionActivity> editController = Robolectric.buildActivity(TransactionActivity.class, editIntent).setup();
        TransactionActivity editActivity = editController.get();
        Map<Long, String> persistedAttrs = db.getAllAttributesForTransaction(savedTxId);

        assertNotNull(editActivity);
        assertTrue(persistedAttrs.isEmpty());
        View attrNode = editActivity.findViewById(R.id.click_attribute);
        assertNotNull("Expected list attribute row to render in edit screen without crashing", attrNode);
        TextView labelView = attrNode.findViewById(R.id.label);
        assertEquals("Payment Method", labelView.getText().toString());
        editController.pause().stop().destroy();
    }

    @Test
    public void getAllAttributesForTransaction_skipsNullValuesFromLegacySqliteRows_withoutThrowingNpe() {
        Attribute unassignedListAttr = createListAttribute("Channel", "Online;Store", null);
        Attribute assignedTextAttr = createTextAttribute("Merchant", null);
        Category category = createExpenseCategoryWithAttributes("Shopping", Arrays.asList(unassignedListAttr, assignedTextAttr));

        Transaction tx = new Transaction();
        tx.fromAccountId = account.id;
        tx.categoryId = category.id;
        tx.fromAmount = -5000;
        long txId = db.insertOrUpdate(tx, Collections.emptyList());

        insertRawTransactionAttributeRow(txId, unassignedListAttr.id, null);
        insertRawTransactionAttributeRow(txId, assignedTextAttr.id, "Bookstore");
        insertRawTransactionAttributeRow(txId, SystemAttribute.DELETE_AFTER_EXPIRED.id, null);

        Intent editIntent = new Intent(ApplicationProvider.getApplicationContext(), TransactionActivity.class);
        editIntent.putExtra(AbstractTransactionActivity.TRAN_ID_EXTRA, txId);

        Map<Long, String> categoryAttrs = db.getAllAttributesForTransaction(txId);
        EnumMap<SystemAttribute, String> systemAttrs = db.getSystemAttributesForTransaction(txId);
        long duplicatedTxId = db.duplicateTransaction(txId);
        Map<Long, String> duplicatedAttrs = db.getAllAttributesForTransaction(duplicatedTxId);
        ActivityController<TransactionActivity> editController = Robolectric.buildActivity(TransactionActivity.class, editIntent).setup();

        assertEquals(1, categoryAttrs.size());
        assertFalse(categoryAttrs.containsKey(unassignedListAttr.id));
        assertEquals("Bookstore", categoryAttrs.get(assignedTextAttr.id));
        assertTrue(systemAttrs.isEmpty());
        assertEquals(1, duplicatedAttrs.size());
        assertEquals("Bookstore", duplicatedAttrs.get(assignedTextAttr.id));
        assertNotNull(editController.get());
        editController.pause().stop().destroy();
    }

    @Test
    public void categorySelectorAttributes_omitsUnassignedListAttribute_andKeepsDefaultOrAssignedValues() {
        Attribute unassignedNoDefault = createListAttribute("Tag", "Personal;Work", null);
        Attribute listWithDefault = createListAttribute("Method", "Cash;Card", "Card");
        Attribute textWithDefault = createTextAttribute("NoteAttr", "Receipt-01");
        Category category = createExpenseCategoryWithAttributes(
                "Office",
                Arrays.asList(unassignedNoDefault, listWithDefault, textWithDefault)
        );

        ActivityController<TransactionActivity> controller = Robolectric.buildActivity(TransactionActivity.class).setup();
        TransactionActivity activity = controller.get();
        LinearLayout hostLayout = new LinearLayout(activity);
        CategorySelector<TransactionActivity> selector = buildSelectorWithAttributesLayout(activity, hostLayout);
        selector.selectCategory(category.id, false);
        selector.addAttributes(new Transaction());

        Transaction tx = new Transaction();
        tx.fromAccountId = account.id;
        tx.categoryId = category.id;
        tx.fromAmount = -1200;

        List<TransactionAttribute> collected = selector.getAttributes();
        long txId = db.insertOrUpdate(tx, collected);
        Map<Long, String> savedMap = db.getAllAttributesForTransaction(txId);

        assertEquals(2, collected.size());
        assertEquals(2, savedMap.size());
        assertFalse(savedMap.containsKey(unassignedNoDefault.id));
        assertEquals("Card", savedMap.get(listWithDefault.id));
        assertEquals("Receipt-01", savedMap.get(textWithDefault.id));
        controller.pause().stop().destroy();
    }

    @Test
    public void insertOrUpdateSplitTransaction_ignoresNullEntriesInSplitCategoryAttributesMap() {
        Attribute listAttr = createListAttribute("SubType", "A;B", null);
        Attribute textAttr = createTextAttribute("Vendor", null);
        Category childCategory = createExpenseCategoryWithAttributes("Utilities", Arrays.asList(listAttr, textAttr));

        Transaction splitChild = new Transaction();
        splitChild.categoryId = childCategory.id;
        splitChild.fromAmount = -3000;
        Map<Long, String> rawSplitMap = new HashMap<>();
        rawSplitMap.put(listAttr.id, null);
        rawSplitMap.put(textAttr.id, "Electric Co");
        splitChild.categoryAttributes = rawSplitMap;

        Transaction parent = new Transaction();
        parent.fromAccountId = account.id;
        parent.categoryId = CategoryBuilder.split(db).id;
        parent.fromAmount = -3000;
        parent.splits = Collections.singletonList(splitChild);

        long parentId = db.insertOrUpdate(parent, Collections.emptyList());
        List<Transaction> savedSplits = db.getSplitsForTransaction(parentId);
        Map<Long, String> splitAttrs = db.getAllAttributesForTransaction(savedSplits.get(0).id);

        assertEquals(1, savedSplits.size());
        assertEquals(1, splitAttrs.size());
        assertFalse(splitAttrs.containsKey(listAttr.id));
        assertEquals("Electric Co", splitAttrs.get(textAttr.id));
    }

    private Attribute createListAttribute(String title, String listValues, String defaultValue) {
        Attribute attr = new Attribute();
        attr.title = title;
        attr.type = Attribute.TYPE_LIST;
        attr.listValues = listValues;
        attr.defaultValue = defaultValue;
        attr.id = db.insertOrUpdate(attr);
        return attr;
    }

    private Attribute createTextAttribute(String title, String defaultValue) {
        Attribute attr = new Attribute();
        attr.title = title;
        attr.type = Attribute.TYPE_TEXT;
        attr.defaultValue = defaultValue;
        attr.id = db.insertOrUpdate(attr);
        return attr;
    }

    private Category createExpenseCategoryWithAttributes(String title, List<Attribute> attributes) {
        Category category = new Category();
        category.title = title;
        category.makeThisCategoryExpense();
        category.id = db.insertOrUpdate(category, attributes);
        return category;
    }

    private void insertRawTransactionAttributeRow(long transactionId, long attributeId, String value) {
        ContentValues values = new ContentValues();
        values.put(TransactionAttributeColumns.TRANSACTION_ID, transactionId);
        values.put(TransactionAttributeColumns.ATTRIBUTE_ID, attributeId);
        values.put(TransactionAttributeColumns.VALUE, value);
        db.db().insert(DatabaseHelper.TRANSACTION_ATTRIBUTE_TABLE, null, values);
    }

    private CategorySelector<TransactionActivity> buildSelectorWithAttributesLayout(
            TransactionActivity activity,
            LinearLayout hostLayout
    ) {
        NodeInflater nodeInflater = new NodeInflater(LayoutInflater.from(activity));
        ActivityLayout layout = new ActivityLayout(nodeInflater, new NoOpLayoutListener());
        CategorySelector<TransactionActivity> selector = new CategorySelector<>(activity, db, layout);
        selector.createNode(hostLayout, CategorySelector.SelectorType.TRANSACTION);
        selector.createAttributesLayout(hostLayout);
        return selector;
    }

    private static class NoOpLayoutListener implements ActivityLayoutListener {
        @Override
        public void onClick(View v) {}

        @Override
        public void onSelected(int id, List<? extends MultiChoiceItem> items) {}

        @Override
        public void onSelectedId(int id, long selectedId) {}

        @Override
        public void onSelectedPos(int id, int selectedPos) {}
    }
}
