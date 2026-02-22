package com.recall.ui;

import com.recall.model.ActorKind;
import com.recall.model.ReplayActorSnapshot;
import com.recall.model.ReplayGraphicsSnapshot;
import com.recall.model.ReplayProjectileSnapshot;
import com.recall.model.ReplayTickSnapshot;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JPanel;

public class ReplayCanvas extends JPanel
{
    private static final int SCENE_TILES = 104;

    private ReplayTickSnapshot tickSnapshot;
    private SceneMapSnapshot sceneMapSnapshot;
    private int timelineIndex = -1;
    private int timelineSize;

    private final List<int[]> localTrail = new ArrayList<>();
    private int localTrailPlane = Integer.MIN_VALUE;

    public ReplayCanvas()
    {
        setBackground(new Color(18, 20, 25));
        setMinimumSize(new java.awt.Dimension(220, 180));
    }

    public void setTickSnapshot(ReplayTickSnapshot tickSnapshot, int timelineIndex, int timelineSize)
    {
        this.tickSnapshot = tickSnapshot;
        this.timelineIndex = timelineIndex;
        this.timelineSize = Math.max(0, timelineSize);
        updateTrail(tickSnapshot);
        repaint();
    }

    public void setSceneMapSnapshot(SceneMapSnapshot sceneMapSnapshot)
    {
        this.sceneMapSnapshot = sceneMapSnapshot;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics)
    {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int width = getWidth();
        int height = getHeight();
        g.setColor(new Color(17, 19, 24));
        g.fillRect(0, 0, width, height);

        if (tickSnapshot == null)
        {
            g.dispose();
            return;
        }

        drawSceneMap(g, 0, 0, width, height);
        g.dispose();
    }

    private void drawSceneMap(Graphics2D g, int x, int y, int w, int h)
    {
        SceneMapSnapshot snapshot = sceneMapSnapshot;
        if (snapshot == null || !snapshot.isValid() || snapshot.getMapImage() == null)
        {
            drawFallback(g, x, y, w, h, "Scene snapshot unavailable.");
            return;
        }

        int drawX = x;
        int drawY = y;
        int drawW = Math.max(1, w);
        int drawH = Math.max(1, h);

        g.setColor(new Color(10, 12, 16));
        g.fillRect(drawX, drawY, drawW, drawH);
        g.drawImage(snapshot.getMapImage(), drawX, drawY, drawW, drawH, null);

        double tilePxX = drawW / (double) SCENE_TILES;
        double tilePxY = drawH / (double) SCENE_TILES;
        g.setStroke(new BasicStroke(1.4f));

        drawTrail(g, drawX, drawY, tilePxX, tilePxY, snapshot.getBaseX(), snapshot.getBaseY());
        drawProjectiles(g, drawX, drawY, tilePxX, tilePxY, snapshot.getBaseX(), snapshot.getBaseY());
        drawGraphics(g, drawX, drawY, tilePxX, tilePxY, snapshot.getBaseX(), snapshot.getBaseY());
        drawActors(g, drawX, drawY, tilePxX, tilePxY, snapshot.getBaseX(), snapshot.getBaseY());

        g.setColor(new Color(74, 88, 116));
        g.setStroke(new BasicStroke(2f));
        g.drawRect(drawX, drawY, drawW - 1, drawH - 1);
    }

    private void drawTrail(Graphics2D g, int drawX, int drawY, double tilePxX, double tilePxY, int baseX, int baseY)
    {
        if (localTrail.size() < 2)
        {
            return;
        }

        g.setStroke(new BasicStroke(1.5f));
        for (int i = 1; i < localTrail.size(); i++)
        {
            int[] a = localTrail.get(i - 1);
            int[] b = localTrail.get(i);
            int ax = drawX + tileToPixelX(a[0], tilePxX, baseX);
            int ay = drawY + tileToPixelY(a[1], tilePxY, baseY);
            int bx = drawX + tileToPixelX(b[0], tilePxX, baseX);
            int by = drawY + tileToPixelY(b[1], tilePxY, baseY);
            int alpha = 35 + (i * 160 / localTrail.size());
            g.setColor(new Color(90, 210, 255, Math.min(185, alpha)));
            g.drawLine(ax, ay, bx, by);
        }
    }

    private void drawProjectiles(Graphics2D g, int drawX, int drawY, double tilePxX, double tilePxY, int baseX, int baseY)
    {
        g.setColor(new Color(120, 230, 255, 210));
        for (ReplayProjectileSnapshot projectile : tickSnapshot.getProjectiles())
        {
            if (projectile.getPlane() != tickSnapshot.getPlane())
            {
                continue;
            }

            int px = drawX + tileToPixelX(projectile.getWorldX(), tilePxX, baseX);
            int py = drawY + tileToPixelY(projectile.getWorldY(), tilePxY, baseY);
            if (!isSceneInRange(projectile.getWorldX(), projectile.getWorldY(), baseX, baseY))
            {
                continue;
            }
            g.fillOval(px - 2, py - 2, 4, 4);
        }
    }

    private void drawGraphics(Graphics2D g, int drawX, int drawY, double tilePxX, double tilePxY, int baseX, int baseY)
    {
        g.setColor(new Color(255, 182, 94, 215));
        for (ReplayGraphicsSnapshot fx : tickSnapshot.getGraphics())
        {
            if (fx.getPlane() != tickSnapshot.getPlane())
            {
                continue;
            }

            int px = drawX + tileToPixelX(fx.getWorldX(), tilePxX, baseX);
            int py = drawY + tileToPixelY(fx.getWorldY(), tilePxY, baseY);
            if (!isSceneInRange(fx.getWorldX(), fx.getWorldY(), baseX, baseY))
            {
                continue;
            }
            g.drawOval(px - 3, py - 3, 6, 6);
        }
    }

    private void drawActors(Graphics2D g, int drawX, int drawY, double tilePxX, double tilePxY, int baseX, int baseY)
    {
        for (ReplayActorSnapshot actor : tickSnapshot.getActors())
        {
            if (actor.getPlane() != tickSnapshot.getPlane())
            {
                continue;
            }
            if (!isSceneInRange(actor.getWorldX(), actor.getWorldY(), baseX, baseY))
            {
                continue;
            }

            int px = drawX + tileToPixelX(actor.getWorldX(), tilePxX, baseX);
            int py = drawY + tileToPixelY(actor.getWorldY(), tilePxY, baseY);
            Color color = actorColor(actor.getActorKind());
            int size = actor.getActorKind() == ActorKind.LOCAL_PLAYER ? 8 : 6;

            g.setColor(new Color(0, 0, 0, 190));
            g.fillOval(px - (size / 2) - 1, py - (size / 2) - 1, size + 2, size + 2);
            g.setColor(color);
            g.fillOval(px - (size / 2), py - (size / 2), size, size);
        }
    }

    private int tileToPixelX(int worldX, double tilePxX, int baseX)
    {
        int sceneX = worldX - baseX;
        return (int) Math.round((sceneX + 0.5) * tilePxX);
    }

    private int tileToPixelY(int worldY, double tilePxY, int baseY)
    {
        int sceneY = worldY - baseY;
        return (int) Math.round((SCENE_TILES - sceneY - 0.5) * tilePxY);
    }

    private static boolean isSceneInRange(int worldX, int worldY, int baseX, int baseY)
    {
        int sceneX = worldX - baseX;
        int sceneY = worldY - baseY;
        return sceneX >= 0 && sceneY >= 0 && sceneX < SCENE_TILES && sceneY < SCENE_TILES;
    }

    private static void drawFallback(Graphics2D g, int x, int y, int w, int h, String text)
    {
        g.setColor(new Color(12, 14, 18));
        g.fillRect(x, y, w, h);
    }

    private static ReplayActorSnapshot localActor(List<ReplayActorSnapshot> actors)
    {
        for (ReplayActorSnapshot actor : actors)
        {
            if (actor.getActorKind() == ActorKind.LOCAL_PLAYER)
            {
                return actor;
            }
        }
        return null;
    }

    private void updateTrail(ReplayTickSnapshot snapshot)
    {
        if (snapshot == null)
        {
            localTrail.clear();
            localTrailPlane = Integer.MIN_VALUE;
            return;
        }

        ReplayActorSnapshot local = localActor(snapshot.getActors());
        if (local == null)
        {
            return;
        }

        if (localTrailPlane != local.getPlane())
        {
            localTrail.clear();
            localTrailPlane = local.getPlane();
        }

        int[] point = new int[] {local.getWorldX(), local.getWorldY()};
        if (!localTrail.isEmpty())
        {
            int[] last = localTrail.get(localTrail.size() - 1);
            if (last[0] == point[0] && last[1] == point[1])
            {
                return;
            }
        }

        localTrail.add(point);
        while (localTrail.size() > 32)
        {
            localTrail.remove(0);
        }
    }

    private static Color actorColor(ActorKind kind)
    {
        switch (kind)
        {
            case LOCAL_PLAYER:
                return new Color(90, 214, 255);
            case PLAYER:
                return new Color(116, 240, 142);
            case NPC:
            default:
                return new Color(255, 181, 104);
        }
    }
}
