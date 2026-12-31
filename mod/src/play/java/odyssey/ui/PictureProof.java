package odyssey.ui;

import odyssey.home.PictureView;

public final class PictureProof {
    private PictureProof() {}

    public static boolean unlink(Ui ui) {
        return ui.window() != null && linkLabel(ui.window());
    }

    private static boolean linkLabel(Node node) {
        return "Link your account".equals(node.label) || node.kids.stream().anyMatch(PictureProof::linkLabel);
    }

    public static boolean shows(Ui ui, String expected) {
        var window = ui.window();
        if (!(ui.view() instanceof PictureView) || window == null) return false;
        boolean named = window.kids.stream().anyMatch(node -> "sender".equals(node.key));
        return named == !expected.isEmpty() && window.kids.stream()
            .anyMatch(node -> "picture".equals(node.key) && expected.equals(node.value));
    }
}
