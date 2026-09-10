package org.blindassist.app.ui;

import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckedTextView;
import android.widget.Spinner;
import org.blindassist.app.R;

/** Keep native Spinner selection/arrow behavior; theme only its popup rows. */
public final class BlueSpinnerAdapter extends ArrayAdapter<String> {
    private final Spinner spinner;
    public BlueSpinnerAdapter(Spinner spinner,String[] options) {
        super(spinner.getContext(),android.R.layout.simple_spinner_dropdown_item,options);
        this.spinner=spinner;
        setDropDownViewResource(R.layout.spinner_blue_item);
        spinner.setPopupBackgroundResource(R.drawable.spinner_blue_popup);
    }
    @Override public View getDropDownView(int position,View recycled,ViewGroup parent) {
        CheckedTextView row=(CheckedTextView)super.getDropDownView(position,recycled,parent);
        row.setChecked(position==spinner.getSelectedItemPosition());
        return row;
    }
}
