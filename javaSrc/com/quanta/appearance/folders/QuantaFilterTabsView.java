package com.quanta.appearance.folders;

import android.content.Context;
import android.view.MotionEvent;
import org.telegram.ui.Components.FilterTabsView;
import org.telegram.ui.ActionBar.Theme;

public class QuantaFilterTabsView extends FilterTabsView {
    public QuantaFilterTabsView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context, resourcesProvider);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        return super.onInterceptTouchEvent(ev);
    }

    @Override
    public void setTranslationY(float translationY) {
        if (getTranslationY() != translationY) {
            super.setTranslationY(translationY);
            if (getParent() != null) {
                ((android.view.View) getParent()).invalidate();
            }
        }
    }
}
