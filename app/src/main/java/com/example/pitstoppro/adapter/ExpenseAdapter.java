package com.example.pitstoppro.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.Expense;
import com.example.pitstoppro.utils.FormatUtils;

import java.util.List;

/** RecyclerView adapter for Expenses &amp; Analytics history rows (Screen 12). */
public class ExpenseAdapter extends RecyclerView.Adapter<ExpenseAdapter.ViewHolder> {

    private final List<Expense> expenses;

    /**
     * Creates an adapter for displaying expense history rows.
     *
     * @param expenses the list of expenses to bind
     */
    public ExpenseAdapter(List<Expense> expenses) {
        this.expenses = expenses;
    }

    /**
     * Inflates a new {@link ViewHolder} for an expense record row.
     *
     * @param parent   the parent ViewGroup into which the new view will be added
     * @param viewType the view type of the new view
     * @return a new {@link ViewHolder} holding the inflated layout
     */
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_expense_record, parent, false);
        return new ViewHolder(view);
    }

    /**
     * Binds the expense description, subtitle label, and formatted PKR amount to {@code holder}.
     *
     * @param holder   the view holder to update
     * @param position the index of the expense in the backing list
     */
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Expense e = expenses.get(position);
        holder.tvTitle.setText(e.getDescription());
        holder.tvSubtitle.setText(e.getSubtitleLabel());
        holder.tvAmount.setText(FormatUtils.formatPkr(e.getAmountPKR()));
    }

    /**
     * Returns the total number of expense rows.
     *
     * @return the size of the expenses list
     */
    @Override
    public int getItemCount() {
        return expenses.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvTitle;
        final TextView tvSubtitle;
        final TextView tvAmount;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvExpenseTitle);
            tvSubtitle = itemView.findViewById(R.id.tvExpenseSubtitle);
            tvAmount = itemView.findViewById(R.id.tvExpenseAmount);
        }
    }
}
